package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Testes de persistência no SQL Server <b>da aplicação</b> (S7-04), sem a estragar. <b>Só é usado se for pedido</b>
 * com {@code -Dh4y.bd=sqlserver} (S8-06): por omissão os testes correm no H2 isolado de {@link BaseDadosH2}, para
 * nunca tocarem na base de dados de produção. Serve para confirmar que o H2 se comporta como o servidor real.
 * <p>
 * Como funciona:
 * <ol>
 *   <li>abre <b>uma</b> ligação à base de dados real (a de {@code db.properties}) e começa uma transação;</li>
 *   <li>dentro dessa transação apaga o conteúdo das tabelas e põe os dados de referência do
 *       {@code esquema_teste.sql}, para que cada teste comece com a base de dados "limpa";</li>
 *   <li>os DAO (que pedem ligações ao {@link DBConnection}) recebem essa mesma ligação, através de um driver de
 *       teste: o {@code commit()} só marca um ponto de retorno e o {@code rollback()} volta a esse ponto, por isso
 *       os DAO funcionam como na aplicação (incluindo as transações e os erros);</li>
 *   <li>no fim, {@link #fechar()} faz <b>rollback de tudo</b>: os dados reais ficam como estavam, nada foi gravado.</li>
 * </ol>
 * Enquanto um teste corre, as tabelas ficam bloqueadas para os outros utilizadores da base de dados (alguns
 * milissegundos por teste). Convém não correr os testes ao mesmo tempo que o resto do grupo usa a aplicação.
 */
public final class BaseDadosSqlServer implements BaseDadosTeste {

    /** URL que o {@link DBConnection} usa durante o teste: o driver desta classe devolve a ligação partilhada. */
    static final String URL_TESTE = "jdbc:h4y-transacao:sessao";
    /** Só para verificar a classe sem SQL Server: URL JDBC alternativo da "base de dados real". */
    static final String PROPRIEDADE_URL = "h4y.bd.url";

    private static final String PREFIXO_AMBIENTE = "HOTEL4YOU_DB_";
    private static final Pattern CRIAR_TABELA = Pattern.compile("CREATE\\s+TABLE\\s+dbo\\.(\\w+)", Pattern.CASE_INSENSITIVE);
    private static volatile boolean avisado;
    private static boolean driverRegistado;

    private final Connection real;
    private final Sessao sessao;
    private final boolean sqlServer;
    private final String configAnterior;
    private final Path ficheiroConfig;

    private BaseDadosSqlServer(Connection real, boolean sqlServer) throws SQLException {
        this.real = real;
        this.sqlServer = sqlServer;
        this.sessao = new Sessao(real);
        this.configAnterior = System.getProperty(DBConnection.PROPRIEDADE_FICHEIRO);
        try {
            this.ficheiroConfig = Files.createTempFile("hotel4you-teste", ".properties");
            Files.writeString(ficheiroConfig, "db.url=" + URL_TESTE + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- abrir -----------------------------------------------------------------------------------------

    /** @return {@code true} se há configuração para ligar à base de dados real (ficheiro, ambiente ou URL) */
    static boolean configurada() {
        if (System.getProperty(PROPRIEDADE_URL) != null) {
            return true;
        }
        return valor(lerFicheiro(), "user") != null;
    }

    /** @return {@code true} se já falhou ligar ao SQL Server neste arranque (modo automático) */
    static boolean servidorIndisponivel() {
        return avisado;
    }

    static void marcarIndisponivel(String motivo) {
        if (!avisado) {
            avisado = true;
            System.err.println("[testes de persistência] A usar o H2 em memória: " + motivo
                    + ". Para usar o SQL Server: preencha db.properties e use -Dh4y.bd=sqlserver.");
        }
    }

    /**
     * Abre a ligação à base de dados real, começa a transação e prepara os dados de teste.
     *
     * @return a base de dados de teste (tudo o que o teste fizer é desfeito em {@link #fechar()})
     * @throws SQLException se não for possível ligar ou preparar os dados
     */
    static BaseDadosSqlServer abrir() throws SQLException {
        // Inicia o DBConnection (define o TLS do servidor do ISEP) e esquece qualquer configuração anterior.
        DBConnection.recarregarConfiguracao();
        Properties cfg = lerFicheiro();
        String urlAlternativo = System.getProperty(PROPRIEDADE_URL);
        String url = urlAlternativo != null ? urlAlternativo : construirUrl(cfg);
        boolean sqlServer = url.startsWith("jdbc:sqlserver:");
        String user = valor(cfg, "user");
        String password = valor(cfg, "password");
        Connection ligacao = user == null || urlAlternativo != null
                ? DriverManager.getConnection(url)
                : DriverManager.getConnection(url, user, password == null ? "" : password);

        BaseDadosSqlServer bd = null;
        try {
            bd = new BaseDadosSqlServer(ligacao, sqlServer);
            bd.prepararDados();
            bd.sessao.marcar();   // o que está feito até aqui é o "ponto de partida" dos rollbacks dos DAO
            registarDriver();
            TransacaoDriver.sessao = bd.sessao.ligacao();
            System.setProperty(DBConnection.PROPRIEDADE_FICHEIRO, bd.ficheiroConfig.toString());
            DBConnection.recarregarConfiguracao();
            return bd;
        } catch (SQLException | RuntimeException e) {
            if (bd != null) {
                bd.fecharSemErro();
            } else {
                try {
                    ligacao.close();
                } catch (SQLException ignorado) {
                    // só se tentou limpar
                }
            }
            throw e;
        }
    }

    /** Apaga o conteúdo das tabelas e repõe os dados de referência, tudo dentro da transação (nada é gravado). */
    private void prepararDados() throws SQLException {
        String script = lerScriptDoEsquema();
        List<String> tabelas = new ArrayList<>();
        Matcher m = CRIAR_TABELA.matcher(script);
        while (m.find()) {
            tabelas.add(m.group(1));
        }
        if (tabelas.isEmpty()) {
            throw new IllegalStateException("Não encontrei tabelas em " + BaseDadosH2.SCRIPT_ESQUEMA);
        }
        // As tabelas estão no script pela ordem das chaves estrangeiras; apaga-se pela ordem inversa.
        Collections.reverse(tabelas);
        try (Statement st = real.createStatement()) {
            for (String tabela : tabelas) {
                try {
                    st.executeUpdate("DELETE FROM dbo." + tabela);
                } catch (SQLException e) {
                    throw new SQLException("Não foi possível limpar dbo." + tabela + " dentro da transação de teste: "
                            + e.getMessage() + ". Nada foi gravado.", e);
                }
            }
            for (String insercao : insercoes(script)) {
                st.executeUpdate(insercao);
            }
        }
    }

    private static List<String> insercoes(String script) {
        String semComentarios = script.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("--[^\\n]*", " ");
        List<String> resultado = new ArrayList<>();
        for (String instrucao : semComentarios.split(";")) {
            String texto = instrucao.trim();
            if (texto.regionMatches(true, 0, "INSERT INTO", 0, "INSERT INTO".length())) {
                resultado.add(texto);
            }
        }
        return resultado;
    }

    private static String lerScriptDoEsquema() {
        try (InputStream in = BaseDadosSqlServer.class.getResourceAsStream(BaseDadosH2.SCRIPT_ESQUEMA)) {
            if (in == null) {
                throw new IllegalStateException("Falta o script de teste " + BaseDadosH2.SCRIPT_ESQUEMA
                        + " em src/test/resources.");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- BaseDadosTeste --------------------------------------------------------------------------------

    @Override
    public void executar(String... instrucoes) throws SQLException {
        try (Statement st = real.createStatement()) {
            for (String sql : instrucoes) {
                st.execute(sql);
            }
        }
    }

    /**
     * Desfaz tudo o que o teste fez (rollback da transação) e fecha a ligação. Se a base de dados já não tiver
     * uma transação aberta, falha em vez de dar o teste por bom: pode ter sido gravado alguma coisa.
     */
    @Override
    public void fechar() throws SQLException, IOException {
        try {
            if (sqlServer) {
                try (Statement st = real.createStatement(); ResultSet rs = st.executeQuery("SELECT @@TRANCOUNT")) {
                    rs.next();
                    if (rs.getInt(1) < 1) {
                        throw new IllegalStateException("ATENÇÃO: a transação do teste já não existe; pode ter sido "
                                + "gravado algo na base de dados real. Verifique os dados.");
                    }
                }
            }
            real.rollback();
        } finally {
            terminar();
        }
    }

    private void fecharSemErro() {
        try {
            real.rollback();
        } catch (SQLException ignorado) {
            // a ligação vai ser fechada: o servidor desfaz a transação
        } finally {
            try {
                terminar();
            } catch (IOException | SQLException ignorado) {
                // só se tentou limpar
            }
        }
    }

    private void terminar() throws IOException, SQLException {
        TransacaoDriver.sessao = null;
        try {
            real.close();
        } finally {
            if (configAnterior == null) {
                System.clearProperty(DBConnection.PROPRIEDADE_FICHEIRO);
            } else {
                System.setProperty(DBConnection.PROPRIEDADE_FICHEIRO, configAnterior);
            }
            DBConnection.recarregarConfiguracao();
            Files.deleteIfExists(ficheiroConfig);
        }
    }

    // ---- configuração da base de dados real ------------------------------------------------------------

    private static Properties lerFicheiro() {
        Properties props = new Properties();
        Path caminho = Path.of(System.getProperty(DBConnection.PROPRIEDADE_FICHEIRO, DBConnection.FICHEIRO_PREDEFINIDO));
        if (Files.isRegularFile(caminho)) {
            try (var in = Files.newBufferedReader(caminho, StandardCharsets.UTF_8)) {
                props.load(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return props;
    }

    /** Variável de ambiente {@code HOTEL4YOU_DB_<CHAVE>}, senão {@code db.<chave>}; em branco conta como em falta. */
    private static String valor(Properties cfg, String chave) {
        String doAmbiente = System.getenv(PREFIXO_AMBIENTE + chave.toUpperCase());
        if (doAmbiente != null && !doAmbiente.isBlank()) {
            return doAmbiente.trim();
        }
        String doFicheiro = cfg.getProperty("db." + chave);
        return doFicheiro != null && !doFicheiro.isBlank() ? doFicheiro.trim() : null;
    }

    private static String valor(Properties cfg, String chave, String porOmissao) {
        String v = valor(cfg, chave);
        return v != null ? v : porOmissao;
    }

    /** Mesmo URL que o {@code DBConnection} constrói a partir da configuração. */
    private static String construirUrl(Properties cfg) {
        String urlCompleta = valor(cfg, "url");
        if (urlCompleta != null) {
            return urlCompleta;
        }
        if (valor(cfg, "user") == null) {
            throw new IllegalStateException("Falta a configuração da base de dados: preencha db.user e db.password "
                    + "em db.properties (pasta raiz do projeto).");
        }
        return "jdbc:sqlserver://" + valor(cfg, "host", "localhost") + ":" + valor(cfg, "port", "1433")
                + ";databaseName=" + valor(cfg, "name", "Hotel4You")
                + ";encrypt=" + valor(cfg, "encrypt", "true")
                + ";trustServerCertificate=" + valor(cfg, "trustServerCertificate", "true")
                + ";loginTimeout=" + valor(cfg, "loginTimeout", "10")
                + ";socketTimeout=" + valor(cfg, "socketTimeout", "45000") + ";";
    }

    // ---- ligação partilhada e driver de teste ----------------------------------------------------------

    private static synchronized void registarDriver() throws SQLException {
        if (!driverRegistado) {
            DriverManager.registerDriver(new TransacaoDriver());
            driverRegistado = true;
        }
    }

    /**
     * Ligação única do teste, vista pelos DAO. O que muda em relação a uma ligação normal:
     * o {@code commit()} nunca grava (só marca um ponto de retorno), o {@code rollback()} volta ao último ponto
     * marcado (o último "commit" ou o início) e o {@code close()} não fecha nada.
     */
    private static final class Sessao implements InvocationHandler {

        /** Chamadas que passam à ligação real: não terminam nem gravam a transação. */
        private static final java.util.Set<String> ENCAMINHAR = java.util.Set.of(
                "prepareStatement", "createStatement", "prepareCall", "getMetaData", "isValid", "getWarnings",
                "clearWarnings", "getCatalog", "getSchema", "isReadOnly", "getTransactionIsolation",
                "getNetworkTimeout", "getHoldability", "getClientInfo", "getTypeMap", "nativeSQL", "unwrap",
                "isWrapperFor", "setSavepoint", "releaseSavepoint");
        /** Chamadas que mudariam a transação (algumas fazem commit): são ignoradas. */
        private static final java.util.Set<String> IGNORAR = java.util.Set.of(
                "setTransactionIsolation", "setReadOnly", "setNetworkTimeout", "setHoldability", "setClientInfo",
                "setCatalog", "setSchema", "setTypeMap");

        private final Connection real;
        private final Connection ligacao;
        private boolean autoCommit = true;
        private Savepoint ultimo;

        Sessao(Connection real) throws SQLException {
            this.real = real;
            real.setAutoCommit(false);   // transação aberta até ao rollback final
            this.ultimo = real.setSavepoint();
            this.ligacao = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, this);
        }

        Connection ligacao() {
            return ligacao;
        }

        /** O que está feito até agora passa a ser o ponto a que o próximo rollback volta. */
        void marcar() throws SQLException {
            ultimo = real.setSavepoint();
        }

        @Override
        public synchronized Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            switch (metodo.getName()) {
                case "setAutoCommit" -> {
                    boolean novo = (Boolean) args[0];
                    if (novo != autoCommit) {
                        marcar();   // mudar de modo "grava" o que estava pendente
                    }
                    autoCommit = novo;
                    return null;
                }
                case "getAutoCommit" -> {
                    return autoCommit;
                }
                case "commit" -> {
                    if (autoCommit) {
                        throw new SQLException("Cannot commit when autoCommit is enabled.");
                    }
                    marcar();
                    return null;
                }
                case "rollback" -> {
                    if (args != null && args.length == 1) {
                        real.rollback((Savepoint) args[0]);
                        return null;
                    }
                    if (autoCommit) {
                        throw new SQLException("Cannot rollback when autoCommit is enabled.");
                    }
                    real.rollback(ultimo);
                    return null;
                }
                case "close" -> {
                    return null;   // quem fecha é BaseDadosSqlServer.fechar()
                }
                case "isClosed" -> {
                    return false;
                }
                case "equals" -> {
                    return proxy == args[0];
                }
                case "hashCode" -> {
                    return System.identityHashCode(proxy);
                }
                case "toString" -> {
                    return "Ligação de teste (transação sem gravação)";
                }
                default -> {
                    // continua abaixo
                }
            }
            if (IGNORAR.contains(metodo.getName())) {
                return null;
            }
            if (!ENCAMINHAR.contains(metodo.getName())) {
                // Segurança: uma chamada desconhecida pode gravar a transação (ex.: setTransactionIsolation no H2).
                throw new SQLException("Chamada não permitida na ligação de teste: " + metodo.getName());
            }
            try {
                return metodo.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    /** Driver JDBC que só serve para entregar ao {@link DBConnection} a ligação partilhada do teste. */
    private static final class TransacaoDriver implements Driver {

        static volatile Connection sessao;

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            if (!acceptsURL(url)) {
                return null;
            }
            Connection atual = sessao;
            if (atual == null) {
                throw new SQLException("Não há uma sessão de teste aberta.");
            }
            return atual;
        }

        @Override
        public boolean acceptsURL(String url) {
            return URL_TESTE.equals(url);
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }
    }
}
