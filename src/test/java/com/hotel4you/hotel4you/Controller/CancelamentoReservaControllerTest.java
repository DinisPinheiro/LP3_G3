package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ReservaDAOMemoria;
import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.DAO.StockDAOMemoria;
import com.hotel4you.hotel4you.Model.*;
import com.hotel4you.hotel4you.Model.enums.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Cancelamento de reservas com e sem check-in: stock e disponibilidade do quarto. */
class CancelamentoReservaControllerTest {

    private final LocalDate entrada = LocalDate.now().plusDays(10);
    private final LocalDate saida = entrada.plusDays(2);

    private StockDAOMemoria stockDAO;
    private ReservaDAOMemoria reservaDAO;
    private GestaoReservasController controller;
    private Reserva reserva;
    private Quarto quarto;

    @BeforeEach
    void preparar() {
        stockDAO = new StockDAOMemoria();
        stockDAO.guardarArtigo(new Artigo(0, "Toalha", "un", 10));
        Artigo champo = new Artigo(0, "Champô", "un", 10);
        champo.setConsumivel(true);
        stockDAO.guardarArtigo(champo);
        reservaDAO = new ReservaDAOMemoria(stockDAO);

        Sessao sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Ana", Perfil.RECECIONISTA));
        controller = new GestaoReservasController(reservaDAO, new GestaoReservasControllerTest.ClienteDAOEmMemoria(),
                new GestaoReservasControllerTest.QuartoDAOEmMemoria(),
                new ServicoDAOMemoria(), stockDAO, sessao);

        quarto = new Quarto(1, 205, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.NENHUMA, true);
        quarto.definirProduto(new ProdutoQuarto(artigo("Toalha"), 2));
        quarto.definirProduto(new ProdutoQuarto(artigo("Champô"), 3));
        reserva = reservaDAO.inserir(new Reserva(0, new Cliente(1, "Maria", "PT1", "910000000"), quarto,
                entrada, saida));
    }

    private Artigo artigo(String nome) {
        for (Artigo a : stockDAO.listarArtigos()) {
            if (a.getNome().equals(nome)) {
                return a;
            }
        }
        throw new AssertionError("Não existe o artigo " + nome);
    }

    private CartaoMagnetico fazerCheckIn() {
        CartaoMagnetico cartao = new CartaoMagnetico(1001, false);
        reserva.fazerCheckIn(cartao, LocalDateTime.now(), stockDAO.listarArtigos());
        reservaDAO.atualizar(reserva);
        return cartao;
    }

    private boolean quartoOcupado() {
        return reservaDAO.existeSobreposicao(quarto.getId(), entrada, saida);
    }

    @Test
    void cancelarComCheckInGastaSoOsConsumiveis() {
        CartaoMagnetico cartao = fazerCheckIn();

        Reserva cancelada = controller.cancelarReserva(reserva.getId());

        assertEquals(EstadoReserva.CANCELADA, cancelada.getEstado());
        assertFalse(cartao.isAtivo());
        assertEquals(10, artigo("Toalha").getQuantidadeAtual());
        assertEquals(7, artigo("Champô").getQuantidadeAtual());
        List<MovimentoStock> movimentos = stockDAO.listarSaidas();
        assertEquals(1, movimentos.size());
        assertEquals(TipoMovimento.UTILIZACAO, movimentos.get(0).getTipo());
        assertEquals(3, movimentos.get(0).getQuantidade());
    }

    @Test
    void cancelarSemCheckInNaoAlteraOStock() {
        controller.cancelarReserva(reserva.getId());

        assertEquals(10, artigo("Toalha").getQuantidadeAtual());
        assertEquals(10, artigo("Champô").getQuantidadeAtual());
        assertTrue(stockDAO.listarSaidas().isEmpty());
    }

    @Test
    void cancelarSemCheckInLibertaOQuarto() {
        assertTrue(quartoOcupado());

        controller.cancelarReserva(reserva.getId());

        assertFalse(quartoOcupado());
    }

    @Test
    void cancelarComCheckInLibertaOQuarto() {
        fazerCheckIn();
        assertTrue(quartoOcupado());

        controller.cancelarReserva(reserva.getId());

        assertFalse(quartoOcupado());
    }

    @Test
    void depoisDeCancelarPodeReservarAsMesmasDatas() {
        fazerCheckIn();
        controller.cancelarReserva(reserva.getId());

        Reserva nova = reservaDAO.inserir(new Reserva(0, new Cliente(2, "Rui", "PT2", "920000000"), quarto,
                entrada, saida));

        assertEquals(EstadoReserva.PENDENTE, nova.getEstado());
        assertTrue(quartoOcupado());
    }
}
