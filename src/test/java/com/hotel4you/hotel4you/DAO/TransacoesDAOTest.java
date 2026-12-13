package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.ImpostoLinha;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.Montante;
import com.hotel4you.hotel4you.Model.encomenda.PrecoUnitario;
import com.hotel4you.hotel4you.Model.encomenda.Quantidade;
import com.hotel4you.hotel4you.Model.enums.EstadoImportacao;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.UnidadeMedida;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S9-04 Transações e exceções nos DAO. Cada teste força uma falha a meio de uma operação com várias
 * tabelas e confirma que é feito rollback (nada fica gravado) e que o DAO lança uma exceção própria
 * ({@link DAOException}), em vez de um {@link SQLException} ou de esconder a falha.
 */
class TransacoesDAOTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.now().withNano(0);

    private Cliente maria;
    private Quarto quarto;
    private Utilizador gestor;

    @BeforeEach
    void preparar() {
        maria = guardarCliente("Maria Silva", "123456789");
        quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        gestor = guardarUtilizador("gestor1", Perfil.GESTOR);
    }

    // ---- Transação genérica ---------------------------------------------------------------------------

    @Test
    void erroAMeioDaTransacaoDesfazOQueJaTinhaSidoGravado() throws SQLException {
        IllegalStateException erro = assertThrows(IllegalStateException.class,
                () -> SqlUtil.emTransacao("Não foi possível guardar.", conn -> {
                    SqlUtil.executar(conn, "INSERT INTO dbo.Equipamento (Nome) VALUES ('Cofre')", ps -> { });
                    throw new IllegalStateException("regra falhou a meio");
                }));

        assertEquals("regra falhou a meio", erro.getMessage());
        assertEquals(0, contar("SELECT COUNT(*) FROM dbo.Equipamento WHERE Nome = 'Cofre'"));
    }

    @Test
    void erroDeSqlPassaADaoExceptionEDesfazTudo() throws SQLException {
        DAOException erro = assertThrows(DAOException.class,
                () -> SqlUtil.emTransacao("Não foi possível guardar o equipamento.", conn -> {
                    SqlUtil.executar(conn, "INSERT INTO dbo.Equipamento (Nome) VALUES ('Cofre')", ps -> { });
                    SqlUtil.executar(conn, "INSERT INTO dbo.TabelaQueNaoExiste VALUES (1)", ps -> { });
                    return null;
                }));

        assertEquals("Não foi possível guardar o equipamento.", erro.getMessage());
        assertInstanceOf(SQLException.class, erro.getCause());
        assertEquals(0, contar("SELECT COUNT(*) FROM dbo.Equipamento WHERE Nome = 'Cofre'"));
    }

    @Test
    void transacaoSemErrosGravaTudo() throws SQLException {
        int id = SqlUtil.emTransacao("Não foi possível guardar.", conn -> {
            SqlUtil.executar(conn, "INSERT INTO dbo.Equipamento (Nome) VALUES ('Cofre')", ps -> { });
            return SqlUtil.inserirComId(conn, "INSERT INTO dbo.Equipamento (Nome) VALUES ('Secador')", ps -> { });
        });

        assertTrue(id > 0);
        assertEquals(2, contar("SELECT COUNT(*) FROM dbo.Equipamento WHERE Nome IN ('Cofre', 'Secador')"));
    }

    // ---- Check-in com baixa de stock ------------------------------------------------------------------

    @Test
    void checkInSemStockNaBaseDeDadosNaoGuardaOCartaoNemAReserva() throws SQLException {
        Artigo champo = guardarArtigo("Champô", 3);
        Reserva reserva = reservaDAO.inserir(new Reserva(0, maria, quarto, LocalDate.now(), LocalDate.now().plusDays(2),
                List.of(), List.of(new ProdutoReserva(champo, 3))));
        // Outro rececionista acabou de pôr 2 champôs em uso: já só há 1 disponível.
        bd.executar("UPDATE dbo.Artigo SET QuantidadeAtual = 1 WHERE IdArtigo = " + champo.getId());
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        lida.fazerCheckIn(new CartaoMagnetico(1001, false), AGORA);   // o model ainda não sabe

        DAOException erro = assertThrows(DAOException.class, () -> reservaDAO.registarCheckIn(lida, cartaoDAO));

        assertTrue(erro.getMessage().contains("Champô"), erro.getMessage());
        assertEquals(EstadoReserva.PENDENTE, reservaDAO.procurarPorId(reserva.getId()).orElseThrow().getEstado());
        assertTrue(cartaoDAO.listarTodos().isEmpty(), "o cartão não pode ficar gravado sem a reserva");
    }

    @Test
    void checkInComNumeroDeCartaoRepetidoNaoMudaAReserva() {
        cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        Reserva reserva = reservaDAO.inserir(new Reserva(0, maria, quarto, LocalDate.now(), LocalDate.now().plusDays(1)));
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        lida.fazerCheckIn(new CartaoMagnetico(1001, false), AGORA);

        DAOException erro = assertThrows(DAOException.class, () -> reservaDAO.registarCheckIn(lida, cartaoDAO));

        assertTrue(erro.getMessage().contains("1001"));
        Reserva depois = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        assertEquals(EstadoReserva.PENDENTE, depois.getEstado());
        assertEquals(null, depois.getCartao());
        assertEquals(1, cartaoDAO.listarTodos().size());
    }

    @Test
    void checkInBemFeitoGuardaCartaoReservaEProdutosJuntos() throws SQLException {
        Artigo champo = guardarArtigo("Champô", 10);
        Reserva reserva = reservaDAO.inserir(new Reserva(0, maria, quarto, LocalDate.now(), LocalDate.now().plusDays(2),
                List.of(), List.of(new ProdutoReserva(champo, 2))));
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        CartaoMagnetico cartao = new CartaoMagnetico(1001, false);
        lida.fazerCheckIn(cartao, AGORA);

        reservaDAO.registarCheckIn(lida, cartaoDAO);

        assertTrue(cartao.getId() > 0);
        Reserva depois = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        assertEquals(EstadoReserva.CHECK_IN, depois.getEstado());
        assertEquals(1001, depois.getCartao().getNumero());
        assertEquals(8, artigo("Champô").getQuantidadeDisponivel());
    }

    // ---- Check-out com consumos -----------------------------------------------------------------------

    @Test
    void checkOutQueFalhaNoStockNaoDesativaOCartaoNemTerminaAReserva() throws SQLException {
        Reserva reserva = reservaComCheckIn();
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        lida.fazerCheckOut(AGORA);
        // Um consumo de um artigo que entretanto foi apagado: falha a última parte do check-out.
        MovimentoStock consumo = new MovimentoStock(TipoMovimento.UTILIZACAO, 1, AGORA, gestor,
                new Artigo(9999, "Artigo apagado", "un", 0), "Consumo");

        assertThrows(DAOException.class,
                () -> reservaDAO.registarCheckOut(lida, List.of(consumo), cartaoDAO, stockDAO));

        Reserva depois = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        assertEquals(EstadoReserva.CHECK_IN, depois.getEstado());
        assertTrue(depois.getCartao().isAtivo(), "o cartão desativado tem de voltar atrás");
        assertEquals(0, contar("SELECT COUNT(*) FROM dbo.MovimentoStock"));
    }

    @Test
    void checkOutBemFeitoDesativaOCartaoEDescontaOsConsumos() throws SQLException {
        Artigo champo = guardarArtigo("Champô", 10);
        Reserva reserva = reservaComCheckIn();
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        lida.fazerCheckOut(AGORA);
        MovimentoStock consumo = new MovimentoStock(TipoMovimento.UTILIZACAO, 2, AGORA, gestor, champo, "Consumo");

        reservaDAO.registarCheckOut(lida, List.of(consumo), cartaoDAO, stockDAO);

        Reserva depois = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        assertEquals(EstadoReserva.CHECK_OUT, depois.getEstado());
        assertFalse(depois.getCartao().isAtivo());
        assertEquals(8, artigo("Champô").getQuantidadeAtual());
    }

    // ---- Importação com cabeçalho e linhas ------------------------------------------------------------

    @Test
    void ficheiroJaDecididoNaoDaEntradaNemDoCabecalhoNemDasLinhas() throws SQLException {
        Fornecedor fornecedor = guardarFornecedor("PT1");
        ImportacaoDAO importacaoDAO = new ImportacaoDAOSQL();
        ImportacaoFornecedor importacao = importacaoDAO.inserir(new ImportacaoFornecedor(fornecedor, "oc1.xml",
                "OC-1", AGORA));
        // Outro utilizador rejeitou o ficheiro entretanto.
        ImportacaoFornecedor outro = importacaoDAO.procurarPorId(importacao.getId()).orElseThrow();
        outro.rejeitar(gestor, AGORA);
        importacaoDAO.guardarDecisao(outro);
        int encomendasAntes = contar("SELECT COUNT(*) FROM dbo.Encomenda");
        importacao.aprovar(gestor, AGORA);

        DAOException erro = assertThrows(DAOException.class, () -> stockDAO.registarEntradaAprovada(fornecedor,
                encomenda(), List.of(entrada("Champô", 200)), importacao, importacaoDAO));

        assertTrue(erro.getMessage().contains("já foi aprovado ou rejeitado"), erro.getMessage());
        assertEquals(encomendasAntes, contar("SELECT COUNT(*) FROM dbo.Encomenda"));
        assertEquals(0, contar("SELECT COUNT(*) FROM dbo.EncomendaLinha"));
        assertEquals(0, contar("SELECT COUNT(*) FROM dbo.Artigo WHERE Nome = 'Champô'"));
        assertEquals(EstadoImportacao.REJEITADO, importacaoDAO.procurarPorId(importacao.getId()).orElseThrow().getEstado());
    }

    @Test
    void ficheiroPendenteDaEntradaEFicaAprovadoNaMesmaTransacao() throws SQLException {
        Fornecedor fornecedor = guardarFornecedor("PT1");
        ImportacaoDAO importacaoDAO = new ImportacaoDAOSQL();
        ImportacaoFornecedor importacao = importacaoDAO.inserir(new ImportacaoFornecedor(fornecedor, "oc1.xml",
                "OC-1", AGORA));
        importacao.aprovar(gestor, AGORA);

        stockDAO.registarEntradaAprovada(fornecedor, encomenda(), List.of(entrada("Champô", 200)), importacao,
                importacaoDAO);

        assertEquals(EstadoImportacao.APROVADO, importacaoDAO.procurarPorId(importacao.getId()).orElseThrow().getEstado());
        assertEquals(200, artigo("Champô").getQuantidadeAtual());
        assertEquals(1, contar("SELECT COUNT(*) FROM dbo.EncomendaLinha"));
    }

    // ---- Métodos que deixaram de ser void --------------------------------------------------------------

    @Test
    void passagemGuardadaDevolveOId() {
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        PassagemDAO passagemDAO = new PassagemDAOSQL();

        Passagem guardada = passagemDAO.inserir(new Passagem(0, cartao.getId(), 1001, null, null, LocalHotel.PISCINA,
                AGORA));

        assertTrue(guardada.getId() > 0);
    }

    @Test
    void falhaDeSqlChegaAoControllerComoDaoExceptionNuncaComoSqlException() {
        CartaoMagnetico inexistente = new CartaoMagnetico(9999, 5000, false, true);

        DAOException erro = assertThrows(DAOException.class, () -> cartaoDAO.atualizar(inexistente));

        assertTrue(erro.getMessage().contains("não existe"));
    }

    // ---- auxiliares ------------------------------------------------------------------------------------

    /** Reserva de hoje com check-in feito e um cartão ativo. */
    private Reserva reservaComCheckIn() {
        Reserva reserva = reservaDAO.inserir(new Reserva(0, maria, quarto, LocalDate.now(), LocalDate.now().plusDays(2)));
        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        lida.fazerCheckIn(new CartaoMagnetico(1001, false), AGORA);
        reservaDAO.registarCheckIn(lida, cartaoDAO);
        return lida;
    }

    private static EncomendaFornecedor encomenda() {
        Montante semTaxa = new Montante(new BigDecimal("698.00"), "EUR");
        LinhaEncomenda champo = new LinhaEncomenda(1, "CHAMPO", "Agencia", "Champô",
                new Quantidade("Count", 200, UnidadeMedida.UNIDADE), List.of(),
                new PrecoUnitario(new Montante(new BigDecimal("3.49"), "EUR"), 1, UnidadeMedida.UNIDADE),
                new ImpostoLinha("Tax", 1, semTaxa, "VAT", 23, new Montante(new BigDecimal("160.54"), "EUR"), "PT"),
                new Montante(new BigDecimal("858.54"), "EUR"));
        return new EncomendaFornecedor("OC-1", LocalDate.of(2026, 12, 1),
                new FornecedorEncomenda("PT1", "Fornecedor PT1", "Rua", "1", "Porto", "4000-032", "PT", "Portugal"),
                List.of(champo));
    }

    private MovimentoStock entrada(String artigo, int quantidade) {
        return new MovimentoStock(TipoMovimento.ENTRADA, quantidade, AGORA, gestor, new Artigo(0, artigo, "un", 0));
    }

    private static int contar(String sql) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
