package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-09 e S10-11: o ticket ID e o valor cobrado na base de dados, e a eliminação com a API. */
class ReservaEstacionamentoDAOSQLTest extends PersistenciaBase {

    private static final LocalDate ENTRADA = LocalDate.of(2027, 2, 10);
    private static final UUID TICKET = UUID.randomUUID();

    private Reserva reserva;

    @BeforeEach
    void guardarReserva() {
        // 2 noites x 80,00 + 2 x 9,99
        Reserva nova = new Reserva(0, guardarCliente("Maria", "PT1"), guardarQuarto(201, TipoQuarto.DUPLO), ENTRADA,
                ENTRADA.plusDays(2));
        nova.atribuirEstacionamento(TICKET, new BigDecimal("19.98"));
        reserva = reservaDAO.inserir(nova);
    }

    private Reserva lida() {
        return reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
    }

    @Test
    void guardaOTicketIdEOTotalComEstacionamento() {
        assertEquals(TICKET, lida().getTicketEstacionamento());
        assertValor("179.98", lida().calcularTotal());
        assertValor("19.98", lida().getValorEstacionamento());
    }

    @Test
    void oEstacionamentoNaoSePerdeQuandoAReservaEAtualizada() {
        Reserva r = lida();
        r.fazerCheckIn(cartaoDAO.inserir(new CartaoMagnetico(cartaoDAO.proximoNumero(), false)));
        reservaDAO.atualizar(r);
        r = lida();
        r.fazerCheckOut();
        reservaDAO.atualizar(r);

        assertEquals(TICKET, lida().getTicketEstacionamento());
        assertValor("179.98", lida().calcularTotal());
    }

    @Test
    void reservaSemEstacionamentoFicaSemTicket() {
        Reserva sem = reservaDAO.inserir(new Reserva(0, reserva.getCliente(), guardarQuarto(202, TipoQuarto.DUPLO),
                ENTRADA, ENTRADA.plusDays(2)));

        Reserva guardada = reservaDAO.procurarPorId(sem.getId()).orElseThrow();
        assertNull(guardada.getTicketEstacionamento());
        assertValor("160", guardada.calcularTotal());
    }

    @Test
    void seAAcaoFalharAReservaNaoEApagada() {
        assertThrows(IllegalStateException.class, () -> reservaDAO.remover(reserva.getId(), () -> {
            throw new IllegalStateException("API indisponível");
        }));

        assertEquals(TICKET, lida().getTicketEstacionamento());
    }

    @Test
    void apagaDepoisDeAAcaoCorrer() {
        AtomicBoolean correu = new AtomicBoolean();

        reservaDAO.remover(reserva.getId(), () -> correu.set(true));

        assertTrue(correu.get());
        assertTrue(reservaDAO.procurarPorId(reserva.getId()).isEmpty());
    }

    @Test
    void seAReservaNaoPuderSerApagadaAAcaoNaoCorre() {
        Reserva r = lida();
        r.fazerCheckIn(cartaoDAO.inserir(new CartaoMagnetico(cartaoDAO.proximoNumero(), false)));
        reservaDAO.atualizar(r);
        AtomicBoolean correu = new AtomicBoolean();

        assertThrows(DAOException.class, () -> reservaDAO.remover(reserva.getId(), () -> correu.set(true)));

        assertFalse(correu.get());
    }
}
