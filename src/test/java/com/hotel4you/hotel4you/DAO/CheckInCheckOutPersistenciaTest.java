package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.ProdutoQuarto;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência do check-in e do check-out (S7-04): o estado, o cartão e as datas da reserva ficam guardados
 * e voltam iguais quando a reserva é lida; o cartão é desativado no check-out; os produtos do quarto saem
 * do stock disponível no check-in e voltam (ou são consumidos) no check-out.
 */
class CheckInCheckOutPersistenciaTest extends PersistenciaBase {

    private static final LocalDateTime CHECK_IN = LocalDateTime.of(2026, 12, 1, 15, 30, 0);
    private static final LocalDateTime CHECK_OUT = LocalDateTime.of(2026, 12, 3, 11, 5, 0);

    private Cliente cliente;
    private Quarto quarto;
    private Reserva reserva;
    private CartaoMagnetico cartao;

    @BeforeEach
    void guardarReservaPendenteECartao() {
        cliente = guardarCliente("Maria Silva", "PT1");
        quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        LocalDate entrada = LocalDate.of(2026, 12, 1);
        reserva = reservaDAO.inserir(new Reserva(0, cliente, quarto, entrada, entrada.plusDays(2)));
        cartao = cartaoDAO.inserir(new CartaoMagnetico(cartaoDAO.proximoNumero(), false));
    }

    private Reserva lida() {
        return reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
    }

    // ---- check-in -------------------------------------------------------------------------------------

    @Test
    void checkInGuardaOEstadoOCartaoEAHoraDeEntrada() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);

        Reserva guardada = lida();
        assertEquals(EstadoReserva.CHECK_IN, guardada.getEstado());
        assertEquals(CHECK_IN, guardada.getDataCheckIn());
        assertNull(guardada.getDataCheckOut());
        assertEquals(cartao.getId(), guardada.getCartao().getId());
        assertEquals(cartao.getNumero(), guardada.getCartao().getNumero());
        assertTrue(guardada.getCartao().isAtivo());
    }

    @Test
    void reservaComCheckInNaoSePodeApagarNemFicaIntacta() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);

        DAOException erro = assertThrows(DAOException.class, () -> reservaDAO.remover(reserva.getId()));

        assertTrue(erro.getMessage().contains("já teve check-in"));
        assertEquals(EstadoReserva.CHECK_IN, lida().getEstado());
    }

    @Test
    void checkInContinuaAOcuparOQuarto() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);

        assertTrue(reservaDAO.existeSobreposicao(quarto.getId(), reserva.getDataEntrada(), reserva.getDataSaida()));
    }

    @Test
    void checkInComCartaoQueNaoEstaGuardadoNaoEAceiteENadaMuda() {
        reserva.fazerCheckIn(new CartaoMagnetico(1500, false), CHECK_IN);

        DAOException erro = assertThrows(DAOException.class, () -> reservaDAO.atualizar(reserva));

        assertTrue(erro.getMessage().contains("cartão da reserva tem de estar guardado"));
        assertEquals(EstadoReserva.PENDENTE, lida().getEstado());
    }

    @Test
    void doisClientesNaoPartilhamOMesmoCartaoNoSistemaDeGuardar() {
        Cliente rui = guardarCliente("Rui Costa", "PT2");
        Quarto outro = guardarQuarto(202, TipoQuarto.DUPLO);
        Reserva reservaDoRui = reservaDAO.inserir(new Reserva(0, rui, outro, reserva.getDataEntrada(),
                reserva.getDataSaida()));

        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);
        reservaDoRui.fazerCheckIn(cartaoDAO.inserir(new CartaoMagnetico(cartaoDAO.proximoNumero(), false)),
                CHECK_IN);
        reservaDAO.atualizar(reservaDoRui);

        assertEquals(cartao.getId(), lida().getCartao().getId());
        assertFalse(reservaDAO.procurarPorId(reservaDoRui.getId()).orElseThrow().getCartao().getId()
                == cartao.getId());
    }

    // ---- check-out ------------------------------------------------------------------------------------

    @Test
    void checkOutGuardaOEstadoAHoraDeSaidaEDesativaOCartao() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);

        Reserva emCheckIn = lida();
        CartaoMagnetico cartaoDaReserva = emCheckIn.getCartao();
        emCheckIn.fazerCheckOut(CHECK_OUT);
        cartaoDAO.atualizar(cartaoDaReserva);
        reservaDAO.atualizar(emCheckIn);

        Reserva guardada = lida();
        assertEquals(EstadoReserva.CHECK_OUT, guardada.getEstado());
        assertEquals(CHECK_IN, guardada.getDataCheckIn());
        assertEquals(CHECK_OUT, guardada.getDataCheckOut());
        assertFalse(guardada.getCartao().isAtivo());
        assertFalse(cartaoDAO.procurarPorId(cartao.getId()).orElseThrow().isAtivo());
    }

    @Test
    void checkOutLibertaOQuartoParaNovasReservas() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);
        reserva.fazerCheckOut(CHECK_OUT);
        reservaDAO.atualizar(reserva);

        assertFalse(reservaDAO.existeSobreposicao(quarto.getId(), reserva.getDataEntrada(), reserva.getDataSaida()));
        assertEquals(1, reservaDAO.contarPorEstados(List.of(EstadoReserva.CHECK_OUT)));
        assertEquals(0, reservaDAO.contarPorEstados(List.of(EstadoReserva.CHECK_IN)));
    }

    @Test
    void checkOutGuardaOTotalDaReserva() {
        reserva.fazerCheckIn(cartao, CHECK_IN);
        reservaDAO.atualizar(reserva);
        reserva.fazerCheckOut(CHECK_OUT);
        reservaDAO.atualizar(reserva);

        // 2 noites x 80,00 (preço do quarto no momento da reserva)
        assertValor("160.00", lida().calcularTotal());
    }

    // ---- stock ----------------------------------------------------------------------------------------

    private Artigo prepararQuartoComProdutos() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 10);
        Artigo champo = guardarArtigo("Champô", 20);
        bd.executar("UPDATE dbo.Artigo SET Consumivel = 1 WHERE Nome = 'Champô'");
        quarto = quartoDAO.procurarPorId(quarto.getId()).orElseThrow();
        quarto.definirProduto(new ProdutoQuarto(toalhas, 2));
        quarto.definirProduto(new ProdutoQuarto(artigo("Champô"), 3));
        quartoDAO.atualizar(quarto);
        reserva = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
        return toalhas;
    }

    @Test
    void checkInTiraOsProdutosDoQuartoDoStockDisponivel() throws SQLException {
        prepararQuartoComProdutos();
        reserva.fazerCheckIn(cartao, CHECK_IN, stockDAO.listarArtigos());
        reservaDAO.atualizar(reserva);

        Reserva guardada = lida();
        assertEquals(2, guardada.getProdutos().size());
        assertEquals(8, artigo("Toalhas").getQuantidadeDisponivel());
        assertEquals(17, artigo("Champô").getQuantidadeDisponivel());
        // O stock real só muda no check-out (consumíveis).
        assertEquals(10, artigo("Toalhas").getQuantidadeAtual());
        assertEquals(20, artigo("Champô").getQuantidadeAtual());
    }

    @Test
    void checkOutDevolveOsNaoConsumiveisEGastaOsConsumiveisNoStockReal() throws SQLException {
        prepararQuartoComProdutos();
        reserva.fazerCheckIn(cartao, CHECK_IN, stockDAO.listarArtigos());
        reservaDAO.atualizar(reserva);

        Reserva emCheckIn = lida();
        Utilizador rececionista = guardarUtilizador("rececao", Perfil.RECECIONISTA);
        List<MovimentoStock> consumos = emCheckIn.fazerCheckOut(CHECK_OUT, stockDAO.listarArtigos(), rececionista);
        cartaoDAO.atualizar(emCheckIn.getCartao());
        reservaDAO.atualizar(emCheckIn);
        stockDAO.registarSaidas(consumos);

        assertEquals(EstadoReserva.CHECK_OUT, lida().getEstado());
        // Toalhas voltam ao stock; o champô consumido sai definitivamente.
        assertEquals(10, artigo("Toalhas").getQuantidadeAtual());
        assertEquals(10, artigo("Toalhas").getQuantidadeDisponivel());
        assertEquals(17, artigo("Champô").getQuantidadeAtual());
        assertEquals(17, artigo("Champô").getQuantidadeDisponivel());
        List<MovimentoStock> historico = stockDAO.listarSaidas();
        assertEquals(1, historico.size());
        assertEquals(TipoMovimento.UTILIZACAO, historico.get(0).getTipo());
        assertEquals(3, historico.get(0).getQuantidade());
        assertEquals("Champô", historico.get(0).getArtigo().getNome());
        assertEquals("rececao", historico.get(0).getUtilizador().getUsername());
    }

    @Test
    void checkInSemStockSuficienteNaoMudaNada() throws SQLException {
        prepararQuartoComProdutos();
        bd.executar("UPDATE dbo.Artigo SET QuantidadeAtual = 1 WHERE Nome = 'Toalhas'");

        assertThrows(RuntimeException.class,
                () -> reserva.fazerCheckIn(cartao, CHECK_IN, stockDAO.listarArtigos()));

        assertEquals(EstadoReserva.PENDENTE, reserva.getEstado());
        assertEquals(EstadoReserva.PENDENTE, lida().getEstado());
        assertEquals(1, artigo("Toalhas").getQuantidadeDisponivel());
    }
}
