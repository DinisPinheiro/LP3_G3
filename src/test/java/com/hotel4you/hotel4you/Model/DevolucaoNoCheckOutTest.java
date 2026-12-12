package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S9-08: no check-out, os consumíveis ficam como consumo e os outros produtos como devolução, cada um ligado à
 * reserva e ao quarto, para o histórico de cada produto mostrar onde foi usado e devolvido.
 */
class DevolucaoNoCheckOutTest {

    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 6, 15, 0);
    private final Utilizador rececionista = Utilizador.novo("rececao", "rececao123", "Ana", Perfil.RECECIONISTA);

    private Artigo toalhas;
    private Artigo champo;
    private List<Artigo> stock;
    private Reserva reserva;

    @BeforeEach
    void preparar() {
        toalhas = new Artigo(1, "Toalha de banho", "un", 10);
        champo = new Artigo(2, "Champô", "un", 10);
        champo.setConsumivel(true);
        stock = List.of(toalhas, champo);
        Quarto quarto = new Quarto(1, 205, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.NENHUMA, true);
        quarto.definirProduto(new ProdutoQuarto(toalhas, 2));
        quarto.definirProduto(new ProdutoQuarto(champo, 3));
        reserva = new Reserva(7, new Cliente(1, "Maria Silva", "PT123456", "910000000"), quarto,
                LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 8));
        reserva.fazerCheckIn(new CartaoMagnetico(1, 1001, false, true), agora, stock);
    }

    private MovimentoStock de(List<MovimentoStock> movimentos, Artigo artigo) {
        return movimentos.stream().filter(m -> m.getArtigo() == artigo).findFirst().orElseThrow();
    }

    @Test
    void checkOutDaConsumoDosConsumiveisEDevolucaoDosOutrosLigadosAReservaEAoQuarto() {
        List<MovimentoStock> movimentos = reserva.fazerCheckOutComDevolucoes(agora.plusDays(2), stock, rececionista);

        assertEquals(2, movimentos.size());
        MovimentoStock consumo = de(movimentos, champo);
        assertEquals(TipoMovimento.UTILIZACAO, consumo.getTipo());
        assertEquals(3, consumo.getQuantidade());
        assertEquals(7, consumo.getIdReserva());
        assertEquals(205, consumo.getNumeroQuarto());
        MovimentoStock devolucao = de(movimentos, toalhas);
        assertEquals(TipoMovimento.DEVOLUCAO, devolucao.getTipo());
        assertEquals(2, devolucao.getQuantidade());
        assertEquals(7, devolucao.getIdReserva());
        assertEquals("Reserva 7 · Quarto 205", devolucao.descreverReservaQuarto());
        assertTrue(devolucao.getJustificacao().contains("reserva n.º 7"));
    }

    @Test
    void aDevolucaoNaoMudaOStockReal() {
        List<MovimentoStock> movimentos = reserva.fazerCheckOutComDevolucoes(agora.plusDays(2), stock, rececionista);

        assertEquals(10, toalhas.getQuantidadeAtual());
        Artigo copia = new Artigo(1, "Toalha de banho", "un", 10);
        copia.aplicar(de(movimentos, toalhas));
        assertEquals(10, copia.getQuantidadeAtual());
    }

    @Test
    void oCheckOutHabitualContinuaADevolverSoOsConsumos() {
        List<MovimentoStock> consumos = reserva.fazerCheckOut(agora.plusDays(2), stock, rececionista);

        assertEquals(1, consumos.size());
        assertEquals(TipoMovimento.UTILIZACAO, consumos.get(0).getTipo());
    }

    @Test
    void movimentoSemReservaMostraTracoEIdNaoPositivoContaComoNenhum() {
        MovimentoStock entrada = new MovimentoStock(TipoMovimento.ENTRADA, 5, agora, rececionista, toalhas,
                "Encomenda 1", 0, null);

        assertNull(entrada.getIdReserva());
        assertEquals("-", entrada.descreverReservaQuarto());
    }
}
