package com.hotel4you.hotel4you.DAO.db;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.LigacaoIndisponivelException;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Security;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.Properties;

/**
 * Ligação à base de dados Hotel4You (S9-02), no mesmo formato do exemplo de LP2: uma só classe com um
 * método {@link #getConnection()} que abre uma ligação nova com o {@link DriverManager}.
 * <p>
 * Cada operação de um DAO abre a sua ligação e fecha-a no fim, com try-with-resources:
 * <pre>
 * try (Connection conn = DBConnection.getConnection();
 *      PreparedStatement ps = conn.prepareStatement(sql)) {
 *     ...
 * }
 * </pre>
 * Não há pool de ligações, threads próprias nem classes internas. Para não abrir várias ligações numa
 * só operação, cada operação de um DAO faz todas as suas consultas na mesma ligação (S6-01, S9-01).
 * <p>
 * Os dados de acesso vêm de {@code db.properties} (na raiz do projeto, fora do git) ou de variáveis de
 * ambiente {@code HOTEL4YOU_DB_*}; não há credenciais no código.
 */
public final class DBConnection {

    /** Ficheiro com os dados de acesso. */
    public static final String FICHEIRO_PREDEFINIDO = "db.properties";

    /** Propriedade do Java para usar outro ficheiro de configuração (usado nos testes). */
    public static final String PROPRIEDADE_FICHEIRO = "hotel4you.config";

    /** Segundos à espera do login ao servidor (db.loginTimeout). */
    static final int LOGIN_TIMEOUT_SEGUNDOS = 10;
    /** Segundos à espera de uma consulta antes de a cancelar (db.queryTimeout). */
    static final int QUERY_TIMEOUT_SEGUNDOS = 30;
    /** Milissegundos sem resposta da rede antes de desistir (db.socketTimeout); maior que o da consulta. */
    static final int SOCKET_TIMEOUT_MS = 45_000;

    private static final String PREFIXO_AMBIENTE = "HOTEL4YOU_DB_";

    /** Configuração lida de {@code db.properties} (só é lida uma vez). */
    private static Properties configuracao;

    static {
        // Servidor do ISEP antigo: só negoceia TLS 1.0/1.1, que o Java 17 desativa por omissão.
        Security.setProperty("jdk.tls.disabledAlgorithms",
                "SSLv3, DTLSv1.0, RC4, DES, MD5withRSA, DH keySize < 1024, EC keySize < 224, anon, NULL");
        System.setProperty("jdk.tls.client.protocols", "TLSv1,TLSv1.1,TLSv1.2");
    }

    private DBConnection() {
    }

    /**
     * Abre uma ligação nova à base de dados. Quem a pede tem de a fechar (try-with-resources).
     *
     * @return ligação aberta
     * @throws LigacaoIndisponivelException se não for possível ligar (sem rede, servidor em baixo, dados
     *                                      de acesso errados); como nada foi feito, a operação pode ser repetida
     * @throws DAOException                 se faltar a configuração
     */
    public static Connection getConnection() {
        Properties cfg = configuracao();
        String url = construirUrl(cfg);
        String utilizador = valor(cfg, "user", null);
        String password = valor(cfg, "password", "");
        try {
            if (utilizador == null) {
                return DriverManager.getConnection(url);
            }
            return DriverManager.getConnection(url, utilizador, password);
        } catch (SQLException e) {
            throw new LigacaoIndisponivelException("Não foi possível ligar à base de dados Hotel4You. Confirme que "
                    + "tem ligação à rede e que o utilizador e a palavra-chave em '" + FICHEIRO_PREDEFINIDO
                    + "' estão corretos.", e);
        }
    }

    /**
     * Testa a ligação (abre e fecha uma ligação). Usado no arranque da aplicação.
     *
     * @throws DAOException se não for possível ligar
     */
    public static void verificarLigacao() {
        try (Connection conn = getConnection()) {
            if (!conn.isValid(3)) {
                throw new DAOException("A ligação à base de dados Hotel4You foi aberta mas não responde.");
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível testar a ligação à base de dados Hotel4You.", e);
        }
    }

    /**
     * Diz se um erro foi causado pela rede ou pelo servidor não responder (sem ligação, ligação caída,
     * tempo esgotado), e não por um erro nos dados. Nestes casos a operação pode ser repetida.
     *
     * @param erro erro a analisar (são vistas também as causas)
     * @return {@code true} se for uma falha de ligação ou de tempo
     */
    public static boolean eFalhaDeLigacao(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof LigacaoIndisponivelException
                    || causa instanceof SQLTimeoutException
                    || causa instanceof SocketTimeoutException
                    || causa instanceof SocketException) {
                return true;
            }
            if (causa instanceof SQLException sql && sql.getSQLState() != null) {
                String estado = sql.getSQLState();
                // 08xxx = falha na ligação; HY008/HYT00/HYT01 = consulta cancelada por tempo esgotado.
                if (estado.startsWith("08") || estado.equals("HY008") || estado.startsWith("HYT0")) {
                    return true;
                }
            }
            if (causa.getCause() == causa) {
                break;
            }
        }
        return false;
    }

    /**
     * Nome da rede usada nas medições (db.rede no {@code db.properties}, ex.: "casa", "ISEP" ou
     * "dados móveis"). Serve só para identificar as linhas do registo de tempos.
     *
     * @return nome da rede, ou "não indicada"
     */
    public static String rede() {
        return valor(configuracao(), "rede", "não indicada");
    }

    /** Esquece a configuração já lida, para a próxima ligação usar a nova (usado nos testes). */
    public static synchronized void recarregarConfiguracao() {
        configuracao = null;
    }

    private static synchronized Properties configuracao() {
        if (configuracao == null) {
            configuracao = lerFicheiro();
        }
        return configuracao;
    }

    private static Properties lerFicheiro() {
        Properties props = new Properties();
        Path caminho = Path.of(System.getProperty(PROPRIEDADE_FICHEIRO, FICHEIRO_PREDEFINIDO));
        if (Files.isRegularFile(caminho)) {
            try (InputStream in = Files.newInputStream(caminho)) {
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new DAOException("Não foi possível ler o ficheiro de configuração '" + caminho + "'.", e);
            }
        }
        return props;
    }

    /**
     * Constrói o URL JDBC. Os limites de tempo fazem com que uma rede que deixou de responder dê um erro
     * claro, em vez de deixar a aplicação à espera para sempre.
     */
    static String construirUrl(Properties cfg) {
        String urlCompleta = valor(cfg, "url", null);
        if (urlCompleta != null) {
            return urlCompleta;
        }
        if (valor(cfg, "user", null) == null) {
            throw new DAOException("Falta a configuração da base de dados. Verifique '" + FICHEIRO_PREDEFINIDO
                    + "' (na pasta raiz) e preencha db.user e db.password.");
        }
        return "jdbc:sqlserver://" + valor(cfg, "host", "localhost") + ":" + valor(cfg, "port", "1433")
                + ";databaseName=" + valor(cfg, "name", "Hotel4You")
                + ";encrypt=" + valor(cfg, "encrypt", "true")
                + ";trustServerCertificate=" + valor(cfg, "trustServerCertificate", "true")
                + ";loginTimeout=" + inteiro(cfg, "loginTimeout", LOGIN_TIMEOUT_SEGUNDOS)
                + ";queryTimeout=" + inteiro(cfg, "queryTimeout", QUERY_TIMEOUT_SEGUNDOS)
                + ";socketTimeout=" + inteiro(cfg, "socketTimeout", SOCKET_TIMEOUT_MS) + ";";
    }

    private static int inteiro(Properties cfg, String chave, int porOmissao) {
        String texto = valor(cfg, chave, null);
        if (texto == null) {
            return porOmissao;
        }
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            throw new DAOException("O valor de db." + chave + " em '" + FICHEIRO_PREDEFINIDO
                    + "' tem de ser um número inteiro.", e);
        }
    }

    /** Variável de ambiente, senão ficheiro, senão valor por omissão. Valores em branco contam como em falta. */
    private static String valor(Properties cfg, String chave, String porOmissao) {
        String doAmbiente = System.getenv(PREFIXO_AMBIENTE + chave.toUpperCase());
        if (doAmbiente != null && !doAmbiente.isBlank()) {
            return doAmbiente.trim();
        }
        String doFicheiro = cfg.getProperty("db." + chave);
        if (doFicheiro != null && !doFicheiro.isBlank()) {
            return doFicheiro.trim();
        }
        return porOmissao;
    }
}
