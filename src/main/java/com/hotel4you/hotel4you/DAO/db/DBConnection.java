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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.security.Security;

/**
 * Única classe que abre ligações à base de dados Hotel4You (SQL Server do ISEP).
 * <p>
 * Cada operação de um DAO pede uma ligação com {@link #getConnection()} e fecha-a no fim com
 * try-with-resources. Cada operação deve pedir uma só ligação e fazer nela todas as consultas de que
 * precisa (S6-01).
 * <p>
 * S7-05: abrir uma ligação ao servidor do ISEP obriga a várias viagens pela rede (TCP + TLS + login),
 * o que em dados móveis pode levar mais de um segundo. Por isso as ligações vêm de um pool
 * ({@link PoolLigacoes}): o {@code close()} do DAO devolve a ligação ao pool e a operação seguinte
 * reutiliza-a. Há também limites de tempo (login, consulta e rede), para que uma rede que deixou de
 * responder dê um erro claro em vez de deixar a aplicação à espera para sempre.
 * <p>
 * A configuração vem de {@code db.properties} (na raiz do projeto) ou de variáveis de ambiente
 * {@code HOTEL4YOU_DB_*}; não há credenciais no código.
 */
public final class DBConnection {

    public static final String FICHEIRO_PREDEFINIDO = "db.properties";

    public static final String PROPRIEDADE_FICHEIRO = "hotel4you.config";

    private static final int VALIDACAO_SEGUNDOS = 3;
    private static final String PREFIXO_AMBIENTE = "HOTEL4YOU_DB_";
    private static final Logger LOG = Logger.getLogger(DBConnection.class.getName());

    /** Segundos à espera do login ao servidor (pode ser mudado com db.loginTimeout). */
    static final int LOGIN_TIMEOUT_SEGUNDOS = 10;
    /** Segundos à espera de uma consulta antes de a cancelar (db.queryTimeout). */
    static final int QUERY_TIMEOUT_SEGUNDOS = 30;
    /** Milissegundos sem nenhuma resposta da rede antes de desistir (db.socketTimeout); maior que o da consulta. */
    static final int SOCKET_TIMEOUT_MS = 45_000;
    /** Ligações paradas que o pool guarda (db.pool.max). */
    static final int POOL_MAX = 3;

    private static volatile Properties configuracao;
    private static volatile PoolLigacoes pool;

    /** Ligações pedidas pelos DAO desde o arranque (usado nas medições e nos testes da S6-01). */
    private static final AtomicInteger TOTAL_LIGACOES = new AtomicInteger();

    /** Consultas (statements) feitas desde o arranque, em todas as ligações. */
    private static final AtomicInteger TOTAL_CONSULTAS = new AtomicInteger();

    /** Tempo gasto a obter ligações e consultas feitas na operação em curso nesta thread (medições da S7-05). */
    private static final ThreadLocal<long[]> MEDICAO = new ThreadLocal<>();

    /**
     * Resultado de uma medição: quanto tempo se gastou a obter ligações e quantas foram abertas de novo
     * ou reutilizadas do pool.
     *
     * @param msLigacao     milissegundos gastos a obter ligações (abrir ou testar)
     * @param novas         ligações abertas ao servidor
     * @param reutilizadas  ligações que vieram do pool
     * @param consultas     consultas (statements) feitas; cada uma é pelo menos uma ida e volta à rede
     */
    public record Medicao(long msLigacao, int novas, int reutilizadas, int consultas) {
    }

    static {
        // Servidor do ISEP antigo: só negoceia TLS 1.0/1.1, que o Java 17 desativa por omissão.
        Security.setProperty("jdk.tls.disabledAlgorithms",
                "SSLv3, DTLSv1.0, RC4, DES, MD5withRSA, DH keySize < 1024, EC keySize < 224, anon, NULL");
        System.setProperty("jdk.tls.client.protocols", "TLSv1,TLSv1.1,TLSv1.2");
        // Descomenta só para diagnóstico, se continuar a falhar:
        // System.setProperty("javax.net.debug", "ssl:handshake");
    }

    private DBConnection() {
    }

    /**
     * Abre uma ligação nova. Quem a pede é responsável por a fechar (try-with-resources).
     *
     * @return ligação aberta à base de dados
     * @throws DAOException se a configuração estiver em falta ou não for possível ligar
     */
    public static Connection getConnection() {
        PoolLigacoes atual = pool();
        long inicio = System.nanoTime();
        try {
            Connection ligacao = atual.obter();
            TOTAL_LIGACOES.incrementAndGet();
            registarNaMedicao(inicio, atual.ultimaFoiNova());
            return ligacao;
        } catch (SQLException e) {
            registarNaMedicao(inicio, false);
            LOG.log(Level.WARNING, "Falha ao ligar à base de dados", e);
            throw new LigacaoIndisponivelException("Não foi possível ligar à base de dados Hotel4You. Confirme que "
                    + "tem ligação à rede, que os scripts da pasta DATABASE foram executados e que o "
                    + "utilizador e a palavra-chave em '" + FICHEIRO_PREDEFINIDO + "' estão corretos.", e);
        }
    }

    /**
     * Número de ligações pedidas pelos DAO desde o arranque da aplicação (vindas do pool ou novas).
     * Serve para medir quantas ligações uma operação usa (por exemplo, listar uma página de reservas
     * deve usar só uma).
     *
     * @return total de ligações dadas por {@link #getConnection()}
     */
    public static int totalLigacoes() {
        return TOTAL_LIGACOES.get();
    }

    /** @return ligações abertas ao servidor pelo pool atual (cada uma custou TCP + TLS + login) */
    public static int ligacoesAbertasAoServidor() {
        return pool().abertasAoServidor();
    }

    /** @return ligações que o pool atual deu sem abrir uma nova */
    public static int ligacoesReutilizadas() {
        return pool().reutilizadas();
    }

    /** @return ligações dadas aos DAO e ainda não fechadas (no fim de cada operação deve ser 0) */
    public static int ligacoesEmUso() {
        return pool().emUso();
    }

    /** @return ligações paradas guardadas no pool, prontas a reutilizar */
    public static int ligacoesGuardadas() {
        return pool().inativas();
    }

    /**
     * Fecha todas as ligações guardadas no pool. Chamado ao fechar a aplicação. Se depois disso for
     * pedida outra ligação, é criado um pool novo.
     */
    public static void fecharTodas() {
        synchronized (DBConnection.class) {
            PoolLigacoes atual = pool;
            pool = null;
            if (atual != null) {
                atual.fecharTodas();
            }
        }
    }

    /**
     * Número de consultas (statements) feitas desde o arranque. Serve para medir quantas idas à base de
     * dados uma operação faz (por exemplo, listar reservas não deve depender do número de reservas).
     *
     * @return total de statements criados nas ligações do pool
     */
    public static int consultasFeitas() {
        return TOTAL_CONSULTAS.get();
    }

    /** Chamado pelo pool sempre que uma ligação cria um statement. */
    static void registarConsulta() {
        TOTAL_CONSULTAS.incrementAndGet();
        long[] dados = MEDICAO.get();
        if (dados != null) {
            dados[3]++;
        }
    }

    /** Começa a medir, nesta thread, o tempo gasto a obter ligações (usado pelo {@code SegundoPlano}). */
    public static void iniciarMedicao() {
        MEDICAO.set(new long[4]);
    }

    /**
     * Termina a medição começada com {@link #iniciarMedicao()} nesta thread.
     *
     * @return tempo gasto a obter ligações e quantas foram novas ou reutilizadas
     */
    public static Medicao terminarMedicao() {
        long[] dados = MEDICAO.get();
        MEDICAO.remove();
        if (dados == null) {
            return new Medicao(0, 0, 0, 0);
        }
        return new Medicao(dados[0] / 1_000_000, (int) dados[1], (int) dados[2], (int) dados[3]);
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

    private static void registarNaMedicao(long inicio, boolean nova) {
        long[] dados = MEDICAO.get();
        if (dados != null) {
            dados[0] += System.nanoTime() - inicio;
            dados[nova ? 1 : 2]++;
        }
    }

    private static PoolLigacoes pool() {
        PoolLigacoes atual = pool;
        if (atual == null) {
            synchronized (DBConnection.class) {
                if (pool == null) {
                    pool = criarPool(configuracao());
                }
                atual = pool;
            }
        }
        return atual;
    }

    private static PoolLigacoes criarPool(Properties cfg) {
        int maximo = inteiro(cfg, "pool.max", POOL_MAX);
        int queryTimeout = inteiro(cfg, "queryTimeout", QUERY_TIMEOUT_SEGUNDOS);
        return new PoolLigacoes(() -> {
            // Lido a cada abertura: se a configuração estiver errada, o erro aparece ao ligar.
            String url = construirUrl(cfg);
            String utilizador = valor(cfg, "user", null);
            String password = valor(cfg, "password", null);
            return utilizador == null
                    ? DriverManager.getConnection(url)
                    : DriverManager.getConnection(url, utilizador, password == null ? "" : password);
        }, maximo, queryTimeout);
    }

    /**
     * Testa a ligação (abre e fecha uma ligação). Usado no arranque da aplicação.
     *
     * @throws DAOException se não for possível ligar
     */
    public static void verificarLigacao() {
        try (Connection conn = getConnection()) {
            if (!conn.isValid(VALIDACAO_SEGUNDOS)) {
                throw new DAOException("A ligação à base de dados Hotel4You foi aberta mas não responde.");
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível testar a ligação à base de dados Hotel4You.", e);
        }
    }

    /**
     * Esquece a configuração já lida e fecha as ligações guardadas, para que a próxima ligação use a
     * configuração nova (usado nos testes).
     */
    public static void recarregarConfiguracao() {
        synchronized (DBConnection.class) {
            configuracao = null;
            fecharTodas();
        }
    }

    private static Properties configuracao() {
        Properties atual = configuracao;
        if (atual == null) {
            synchronized (DBConnection.class) {
                if (configuracao == null) {
                    configuracao = lerFicheiro();
                }
                atual = configuracao;
            }
        }
        return atual;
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

    static String construirUrl(Properties cfg) {
        String urlCompleta = valor(cfg, "url", null);
        if (urlCompleta != null) {
            return urlCompleta;
        }
        if (valor(cfg, "user", null) == null) {
            throw new DAOException("Falta a configuração da base de dados. Verifique 'db.properties' "
                    + "(na pasta raiz) e preencha db.user e db.password.");
        }
        return "jdbc:sqlserver://" + valor(cfg, "host", "localhost") + ":" + valor(cfg, "port", "1433")
                + ";databaseName=" + valor(cfg, "name", "Hotel4You")
                + ";encrypt=" + valor(cfg, "encrypt", "true")
                + ";trustServerCertificate=" + valor(cfg, "trustServerCertificate", "true")
                + ";loginTimeout=" + inteiro(cfg, "loginTimeout", LOGIN_TIMEOUT_SEGUNDOS)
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
                    + "' tem de ser um número inteiro.");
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
