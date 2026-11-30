package com.hotel4you.hotel4you.DAO.db;

import com.hotel4you.hotel4you.DAO.BaseDadosH2;
import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.LigacaoIndisponivelException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes da abertura e do fecho de ligações no {@link DBConnection} (S6-01) e do pool de ligações e dos
 * limites de tempo (S7-05). Usam uma base de dados H2 em memória, nunca a base de dados do ISEP.
 * <p>
 * Com o pool, o {@code close()} feito pelo DAO devolve a ligação ao pool: para o DAO a ligação fica
 * fechada, mas a ligação ao servidor continua aberta para ser reutilizada.
 */
class DBConnectionTest {

    private BaseDadosH2 bd;

    @BeforeEach
    void criarBaseDeDados() {
        bd = BaseDadosH2.vazia("dbconnection");
    }

    @AfterEach
    void apagarBaseDeDados() throws SQLException, IOException {
        DBConnection.fecharTodas();
        bd.fechar();
    }

    // ---------- Abertura e fecho ----------

    @Test
    void ligacaoEstaAbertaDuranteAOperacaoEFechadaParaODaoNoFim() throws SQLException {
        Connection usada;
        try (Connection conn = DBConnection.getConnection()) {
            usada = conn;
            assertFalse(conn.isClosed());
            assertTrue(conn.isValid(2));
            assertEquals(1, DBConnection.ligacoesEmUso());
            assertEquals(1, bd.ligacoesAbertas());
        }
        assertTrue(usada.isClosed());
        assertEquals(0, DBConnection.ligacoesEmUso());
        // A ligação ao servidor fica guardada no pool para a operação seguinte.
        assertEquals(1, DBConnection.ligacoesGuardadas());
        assertEquals(1, bd.ligacoesAbertas());
    }

    @Test
    void operacaoSeguinteReutilizaALigacaoSemAbrirOutraAoServidor() throws SQLException {
        int pedidasAntes = DBConnection.totalLigacoes();
        for (int i = 0; i < 5; i++) {
            try (Connection conn = DBConnection.getConnection();
                 Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT 1")) {
                assertTrue(rs.next());
            }
        }
        assertEquals(5, DBConnection.totalLigacoes() - pedidasAntes);
        assertEquals(1, DBConnection.ligacoesAbertasAoServidor());
        assertEquals(4, DBConnection.ligacoesReutilizadas());
        assertEquals(1, bd.ligacoesAbertas());
    }

    @Test
    void duasOperacoesAoMesmoTempoUsamLigacoesDiferentes() throws SQLException {
        try (Connection primeira = DBConnection.getConnection();
             Connection segunda = DBConnection.getConnection()) {
            assertNotSame(primeira, segunda);
            assertEquals(2, DBConnection.ligacoesEmUso());
            assertEquals(2, bd.ligacoesAbertas());
        }
        assertEquals(0, DBConnection.ligacoesEmUso());
        assertEquals(2, DBConnection.ligacoesGuardadas());
    }

    @Test
    void poolNaoGuardaMaisLigacoesDoQueOMaximo() throws SQLException {
        List<Connection> abertas = new ArrayList<>();
        for (int i = 0; i < DBConnection.POOL_MAX + 2; i++) {
            abertas.add(DBConnection.getConnection());
        }
        for (Connection conn : abertas) {
            conn.close();
        }
        assertEquals(0, DBConnection.ligacoesEmUso());
        assertEquals(DBConnection.POOL_MAX, DBConnection.ligacoesGuardadas());
        assertEquals(DBConnection.POOL_MAX, bd.ligacoesAbertas());
    }

    @Test
    void fecharTodasFechaAsLigacoesNoServidor() throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            assertTrue(conn.isValid(2));
        }
        assertEquals(1, bd.ligacoesAbertas());

        DBConnection.fecharTodas();

        assertEquals(0, bd.ligacoesAbertas());
    }

    @Test
    void ligacaoDevolvidaJaNaoPodeSerUsadaNemFechadaDuasVezes() throws SQLException {
        Connection conn = DBConnection.getConnection();
        conn.close();
        conn.close();

        assertThrows(SQLException.class, conn::createStatement);
        assertEquals(0, DBConnection.ligacoesEmUso());
        assertEquals(1, DBConnection.ligacoesGuardadas());
    }

    @Test
    void statementEsquecidoAbertoEFechadoQuandoALigacaoEDevolvida() throws SQLException {
        Statement esquecido;
        try (Connection conn = DBConnection.getConnection()) {
            esquecido = conn.createStatement();
            esquecido.executeQuery("SELECT 1");
        }
        assertTrue(esquecido.isClosed());
    }

    @Test
    void transacaoAMeioEDesfeitaAntesDeAligacaoSerReutilizada() throws SQLException {
        bd.executar("CREATE TABLE Teste (Id INT)");
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement()) {
            conn.setAutoCommit(false);
            st.executeUpdate("INSERT INTO Teste VALUES (1)");
            // Sem commit: o DAO falhou a meio.
        }
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM Teste")) {
            assertTrue(conn.getAutoCommit());
            rs.next();
            assertEquals(0, rs.getInt(1));
        }
        assertEquals(1, DBConnection.ligacoesReutilizadas());
    }

    @Test
    void ligacaoQueCaiuNaoVoltaAoPool() throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            // Simula a rede a cair: a ligação real ao servidor fecha-se.
            conn.unwrap(Connection.class).close();
        }
        assertEquals(0, DBConnection.ligacoesGuardadas());

        try (Connection nova = DBConnection.getConnection()) {
            assertTrue(nova.isValid(2));
        }
        assertEquals(2, DBConnection.ligacoesAbertasAoServidor());
    }

    @Test
    void verificarLigacaoDeixaUmaLigacaoProntaNoPool() throws SQLException {
        DBConnection.verificarLigacao();
        assertEquals(0, DBConnection.ligacoesEmUso());
        assertEquals(1, DBConnection.ligacoesGuardadas());

        try (Connection conn = DBConnection.getConnection()) {
            assertTrue(conn.isValid(2));
        }
        assertEquals(1, DBConnection.ligacoesAbertasAoServidor());
    }

    // ---------- Limites de tempo ----------

    @Test
    void cadaConsultaTemUmTempoMaximo() throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement();
             Statement ps = conn.prepareStatement("SELECT 1")) {
            assertEquals(DBConnection.QUERY_TIMEOUT_SEGUNDOS, st.getQueryTimeout());
            assertEquals(DBConnection.QUERY_TIMEOUT_SEGUNDOS, ps.getQueryTimeout());
        }
    }

    @Test
    void tempoMaximoDaConsultaPodeSerMudadoNaConfiguracao() throws SQLException, IOException {
        comConfiguracao("db.url=jdbc:h2:mem:dbconnection;MODE=MSSQLServer;DB_CLOSE_DELAY=-1\n"
                + "db.queryTimeout=5");
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement()) {
            assertEquals(5, st.getQueryTimeout());
        }
    }

    @Test
    void urlDoSqlServerTemTempoMaximoDeLoginEDeRede() {
        Properties cfg = new Properties();
        cfg.setProperty("db.user", "grupo");
        cfg.setProperty("db.host", "servidor");
        String url = DBConnection.construirUrl(cfg);
        assertTrue(url.contains("loginTimeout=" + DBConnection.LOGIN_TIMEOUT_SEGUNDOS + ";"));
        assertTrue(url.contains("socketTimeout=" + DBConnection.SOCKET_TIMEOUT_MS + ";"));
        // O tempo da rede tem de ser maior que o da consulta, para a consulta ser cancelada primeiro.
        assertTrue(DBConnection.SOCKET_TIMEOUT_MS > DBConnection.QUERY_TIMEOUT_SEGUNDOS * 1000);

        cfg.setProperty("db.loginTimeout", "20");
        assertTrue(DBConnection.construirUrl(cfg).contains("loginTimeout=20;"));
    }

    @Test
    void valorDeTempoInvalidoDaMensagemClara() {
        Properties cfg = new Properties();
        cfg.setProperty("db.user", "grupo");
        cfg.setProperty("db.socketTimeout", "muito");
        DAOException erro = assertThrows(DAOException.class, () -> DBConnection.construirUrl(cfg));
        assertTrue(erro.getMessage().contains("db.socketTimeout"));
    }

    // ---------- Erros de ligação ----------

    @Test
    void servidorInacessivelDaMensagemClaraEPodeSerRepetido() throws IOException {
        comConfiguracao("db.url=jdbc:hotel4you-servidor-inexistente:teste");

        LigacaoIndisponivelException erro = assertThrows(LigacaoIndisponivelException.class,
                DBConnection::getConnection);
        assertTrue(erro.getMessage().startsWith("Não foi possível ligar à base de dados Hotel4You"));
        assertTrue(DBConnection.eFalhaDeLigacao(erro));
        assertEquals(0, DBConnection.ligacoesEmUso());
        assertThrows(DAOException.class, DBConnection::verificarLigacao);
    }

    @Test
    void semUtilizadorNaConfiguracaoDaMensagemClara() throws IOException {
        comConfiguracao("db.host=localhost");

        DAOException erro = assertThrows(DAOException.class, DBConnection::getConnection);
        assertTrue(erro.getMessage().contains("db.properties"));
        assertFalse(DBConnection.eFalhaDeLigacao(erro));
    }

    @Test
    void reconheceAsFalhasDeRedeEDeTempo() {
        assertTrue(DBConnection.eFalhaDeLigacao(new SQLTimeoutException("A consulta demorou demasiado")));
        assertTrue(DBConnection.eFalhaDeLigacao(new SQLException("Ligação perdida", "08S01")));
        assertTrue(DBConnection.eFalhaDeLigacao(new SQLException("Cancelada", "HY008")));
        assertTrue(DBConnection.eFalhaDeLigacao(
                new DAOException("Não foi possível consultar", new SocketTimeoutException("Read timed out"))));

        assertFalse(DBConnection.eFalhaDeLigacao(new SQLException("NIF repetido", "23000")));
        assertFalse(DBConnection.eFalhaDeLigacao(new DAOException("Não foi possível consultar")));
        assertFalse(DBConnection.eFalhaDeLigacao(new IllegalArgumentException("Escolha um quarto.")));
    }

    // ---------- Medições ----------

    @Test
    void medicaoSeparaLigacoesNovasDasReutilizadas() throws SQLException {
        DBConnection.iniciarMedicao();
        try (Connection conn = DBConnection.getConnection()) {
            assertTrue(conn.isValid(2));
        }
        try (Connection conn = DBConnection.getConnection()) {
            assertTrue(conn.isValid(2));
        }
        DBConnection.Medicao medicao = DBConnection.terminarMedicao();

        assertEquals(1, medicao.novas());
        assertEquals(1, medicao.reutilizadas());
        assertEquals(0, medicao.consultas());
        assertTrue(medicao.msLigacao() >= 0);
        // Sem medição começada, não há nada a contar.
        assertEquals(new DBConnection.Medicao(0, 0, 0, 0), DBConnection.terminarMedicao());
    }

    @Test
    void medicaoContaAsConsultasFeitas() throws SQLException {
        int antes = DBConnection.consultasFeitas();
        DBConnection.iniciarMedicao();
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement();
             Statement ps = conn.prepareStatement("SELECT 1")) {
            st.executeQuery("SELECT 1");
        }
        DBConnection.Medicao medicao = DBConnection.terminarMedicao();

        assertEquals(2, medicao.consultas());
        assertEquals(2, DBConnection.consultasFeitas() - antes);
    }

    /** Troca a configuração do DBConnection só para este teste (o @AfterEach repõe a anterior). */
    private static void comConfiguracao(String conteudo) throws IOException {
        Path ficheiro = Files.createTempFile("hotel4you-teste", ".properties");
        ficheiro.toFile().deleteOnExit();
        Files.writeString(ficheiro, conteudo, StandardCharsets.UTF_8);
        System.setProperty(DBConnection.PROPRIEDADE_FICHEIRO, ficheiro.toString());
        DBConnection.recarregarConfiguracao();
    }
}
