package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.estacionamento.Estacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.LugarDisponivel;
import com.hotel4you.hotel4you.Model.estacionamento.PedidoEstacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-08: disponibilidade dos lugares; S10-12: filtro por estado. */
class EstacionamentoTest {

    private static final LocalDate HOJE = LocalDate.of(2027, 2, 1);
    private static final LocalDate DIA_10 = LocalDate.of(2027, 2, 10);
    private static final LocalDate DIA_12 = LocalDate.of(2027, 2, 12);

    private static Lugar lugar(String codigo, boolean ocupado) {
        return new Lugar(codigo, new BigDecimal("9.99"), true, ocupado);
    }

    private static Ticket ticket(String lugar, LocalDate de, LocalDate ate, boolean ativo) {
        return new Ticket(UUID.randomUUID(), "1", "AA-00-AA", Estacionamento.inicio(de), Estacionamento.fim(ate),
                lugar, ativo);
    }

    /** Estado do lugar P01 entre os dias 10 e 12, com estes tickets. */
    private static boolean livre(Ticket... tickets) {
        return Estacionamento.disponibilidade(List.of(lugar("P01", false)), List.of(tickets), DIA_10, DIA_12, HOJE)
                .get(0).livre();
    }

    @Test
    void ticketQueSeSobrepoeOcupaOLugar() {
        assertFalse(livre(ticket("P01", DIA_10, DIA_12, true)));
        assertFalse(livre(ticket("P01", DIA_10.minusDays(3), DIA_10.plusDays(1), true)));
        assertFalse(livre(ticket("P01", DIA_10.plusDays(1), DIA_12.plusDays(5), true)));
        assertFalse(livre(ticket("P01", DIA_10.minusDays(3), DIA_12.plusDays(5), true)));
    }

    @Test
    void ticketQueNaoSeSobrepoeDeixaOLugarLivre() {
        assertTrue(livre(ticket("P01", DIA_10.minusDays(5), DIA_10.minusDays(2), true)));
        assertTrue(livre(ticket("P01", DIA_12.plusDays(1), DIA_12.plusDays(3), true)));
        // Sai no dia em que o outro entra, e entra no dia em que o outro sai.
        assertTrue(livre(ticket("P01", DIA_10.minusDays(2), DIA_10, true), ticket("P01", DIA_12, DIA_12.plusDays(1), true)));
    }

    @Test
    void ticketInativoOuDeOutroLugarNaoConta() {
        assertTrue(livre(ticket("P01", DIA_10, DIA_12, false)));
        assertTrue(livre(ticket("P02", DIA_10, DIA_12, true)));
    }

    @Test
    void aOcupacaoAtualSoContaSeAReservaComecarHoje() {
        List<Lugar> lugares = List.of(lugar("P01", true), lugar("P02", false));

        List<LugarDisponivel> hoje = Estacionamento.disponibilidade(lugares, List.of(), HOJE, DIA_10, HOJE);
        List<LugarDisponivel> depois = Estacionamento.disponibilidade(lugares, List.of(), DIA_10, DIA_12, HOJE);

        assertFalse(hoje.get(0).livre());
        assertTrue(hoje.get(1).livre());
        assertTrue(depois.get(0).livre());
    }

    @Test
    void reservaQueComecaHojeTambemVeOsTicketsDosDiasSeguintes() {
        assertFalse(Estacionamento.disponibilidade(List.of(lugar("P01", false)),
                List.of(ticket("P01", DIA_10, DIA_12, true)), HOJE, DIA_12, HOJE).get(0).livre());
    }

    @Test
    void oValorEMultiplicadoPelasNoites() {
        assertEquals(new BigDecimal("29.97"), Estacionamento.valor(lugar("P01", false), 3));
        assertEquals(BigDecimal.ZERO, Estacionamento.valor(null, 3));
    }

    @Test
    void filtraOsTicketsPorEstado() {
        Ticket ativo = ticket("P01", DIA_10, DIA_12, true);
        Ticket inativo = ticket("P02", DIA_10, DIA_12, false);
        List<Ticket> todos = List.of(ativo, inativo);

        assertEquals(List.of(ativo), Estacionamento.filtrar(todos, true));
        assertEquals(List.of(inativo), Estacionamento.filtrar(todos, false));
        assertEquals(todos, Estacionamento.filtrar(todos, null));
    }

    @Test
    void oPedidoPrecisaDeLugarEDeMatriculaValida() {
        assertEquals("AA-00-BB", new PedidoEstacionamento("P01", " aa 00 bb ").matricula());
        assertThrows(IllegalArgumentException.class, () -> new PedidoEstacionamento("P01", ""));
        assertThrows(IllegalArgumentException.class, () -> new PedidoEstacionamento("P01", null));
        assertThrows(IllegalArgumentException.class, () -> new PedidoEstacionamento("P01", "AA;00"));
        assertThrows(IllegalArgumentException.class, () -> new PedidoEstacionamento(null, "AA-00-BB"));
    }
}
