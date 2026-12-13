package com.hotel4you.hotel4you.DAO.db;

import com.hotel4you.hotel4you.DAO.BaseDadosH2;
import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.LigacaoIndisponivelException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes da ligação simples à base de dados (S9-02): cada operação abre a sua ligação e fecha-a no fim
 * (try-with-resources), e uma falha de ligação dá uma mensagem clara e pode ser repetida. Usam uma base
 * de dados H2 em memória, nunca a base de dados do ISEP.
 */
class DBConnectionTest {

    private BaseDadosH2 bd;

    @BeforeEach
    void criarBaseDeDados() {
        bd = BaseDadosH2.vazia("dbconnection");
    }

    @AfterEach
    void apagarBaseDeDados() throws SQLException, IOException {
        bd.fechar();
    }

    // ---------- Abertura e fecho ----------

    @Test
    void ligacaoEstaAbertaDuranteAOperacaoEFechadaNoFim() throws SQLException {
        Connection usada;
        try (Connection conn = DBConnection.getConnection()) {
            usada = conn;
            assertFalse(conn.isClosed());
            assertTrue(conn.isValid(2));
            assertEquals(1, bd.ligacoesAbertas());
        }
        // Sem pool: o close() fecha mesmo a ligação ao servidor.
        assertTrue(usada.isClosed());
        assertEquals(0, bd.ligacoesAbertas());
    }

    @Test
    void cadaOperacaoAbreASuaPropriaLigacao() throws SQLException {
        try (Connection primeira = DBConnection.getConnection();
             Connection segunda = DBConnection.getConnection()) {
            assertNotSame(primeira, segunda);
            assertEquals(2, bd.ligacoesAbertas());
        }
        assertEquals(0, bd.ligacoesAbertas());
    }

    @Test
    void ligacaoFechaMesmoQuandoAConsultaFalha() throws SQLException {
        assertThrows(SQLException.class, () -> {
            try (Connection conn = DBConnection.getConnection();
                 Statement st = conn.createStatement()) {
                st.executeQuery("SELECT * FROM TabelaQueNaoExiste");
            }
        });
        assertEquals(0, bd.ligacoesAbertas());
    }

    @Test
    void verificarLigacaoNaoDeixaLigacoesAbertas() throws SQLException {
        DBConnection.verificarLigacao();
        assertEquals(0, bd.ligacoesAbertas());
    }

    @Test
    void classeESimplesSemClassesInternasNemCamposPorThread() {
        // S9-02: uma só classe, sem pool, sem classes internas e sem uma thread (ou ThreadLocal) por ligação.
        assertEquals(0, DBConnection.class.getDeclaredClasses().length);
        for (Field campo : DBConnection.class.getDeclaredFields()) {
            assertFalse(ThreadLocal.class.isAssignableFrom(campo.getType()), campo.getName());
            assertFalse(Thread.class.isAssignableFrom(campo.getType()), campo.getName());
        }
    }

    // ---------- Limites de tempo ----------

    @Test
    void urlDoSqlServerTemTempoMaximoDeLoginEDeRede() {
        Properties cfg = new Properties();
        cfg.setProperty("db.user", "grupo");
        cfg.setProperty("db.host", "servidor");
        String url = DBConnection.construirUrl(cfg);
        assertTrue(url.contains("loginTimeout=" + DBConnection.LOGIN_TIMEOUT_SEGUNDOS + ";"));
        assertTrue(url.contains("queryTimeout=" + DBConnection.QUERY_TIMEOUT_SEGUNDOS + ";"));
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

    /** Troca a configuração do DBConnection só para este teste (o @AfterEach repõe a anterior). */
    private static void comConfiguracao(String conteudo) throws IOException {
        Path ficheiro = Files.createTempFile("hotel4you-teste", ".properties");
        ficheiro.toFile().deleteOnExit();
        Files.writeString(ficheiro, conteudo, StandardCharsets.UTF_8);
        System.setProperty(DBConnection.PROPRIEDADE_FICHEIRO, ficheiro.toString());
        DBConnection.recarregarConfiguracao();
    }
}
