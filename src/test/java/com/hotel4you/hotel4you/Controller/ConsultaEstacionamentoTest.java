package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.DAO.ReservaDAOMemoria;
import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-10: consulta do ticket de uma reserva com uma API simulada. */
class ConsultaEstacionamentoTest {

    private static final UUID ID = UUID.randomUUID();
    private static final LocalDateTime INICIO = LocalDateTime.of(2027, 2, 10, 14, 0);

    /** Como a API real: o GET por id não traz matrícula; a lista traz. */
    private static class ApiSimulada implements ParkingApi {
        private int pedidos;

        @Override
        public List<Lugar> listarLugares() {
            return List.of();
        }

        @Override
        public List<Ticket> listarTickets() {
            pedidos++;
            return List.of(new Ticket(ID, "1", "AA-00-AA", INICIO, INICIO.plusDays(2), "P02", true));
        }

        @Override
        public TicketComQr consultarTicket(UUID id) {
            pedidos++;
            return new TicketComQr(new Ticket(id, "1", null, INICIO, INICIO.plusDays(2), "P02", true),
                    new byte[] {1});
        }

        @Override
        public TicketComQr criarTicket(Ticket ticket) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void atualizarTicket(Ticket ticket) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminarTicket(UUID id) {
            throw new UnsupportedOperationException();
        }
    }

    private final ApiSimulada api = new ApiSimulada();

    private EdicaoReservaController controller() {
        Sessao sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Ana", Perfil.RECECIONISTA));
        return new EdicaoReservaController(new ReservaDAOMemoria(), new ServicoDAOMemoria(), null, sessao, api);
    }

    private static Reserva reserva() {
        return new Reserva(1, new Cliente(1, "Maria", "PT123456", "910000000"),
                new Quarto(1, 202, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.MAR, true),
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 12));
    }

    @Test
    void juntaAMatriculaDaListaAoTicket() {
        Reserva reserva = reserva();
        reserva.setTicketEstacionamento(ID);

        TicketComQr dados = controller().consultarEstacionamento(reserva).orElseThrow();

        assertEquals("AA-00-AA", dados.ticket().matricula());
        assertEquals("P02", dados.ticket().lugar());
    }

    @Test
    void reservaSemEstacionamentoNaoFazPedidos() {
        assertTrue(controller().consultarEstacionamento(reserva()).isEmpty());
        assertEquals(0, api.pedidos);
    }
}
