package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.API.ParkingApiException;
import com.hotel4you.hotel4you.Controller.CheckInCheckOutController;
import com.hotel4you.hotel4you.Controller.GestaoReservasController;
import com.hotel4you.hotel4you.Controller.ParkingApiSimulada;
import com.hotel4you.hotel4you.Controller.Sessao;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.estacionamento.PedidoEstacionamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-11: o ticket ao apagar, ao cancelar e no check-out, com a API simulada a responder e a falhar. Corre com
 * a base de dados de teste porque é a transação que garante que a operação não fica a meio. */
class TicketNoCicloPersistenciaTest extends PersistenciaBase {

    private final LocalDate hoje = LocalDate.now();
    private final ParkingApiSimulada api = new ParkingApiSimulada();
    private final Sessao sessao = new Sessao();
    private GestaoReservasController reservas;
    private CheckInCheckOutController checkInOut;
    private Cliente maria;
    private Quarto quarto;

    @BeforeEach
    void preparar() {
        sessao.iniciar(Utilizador.novo("gestor", "gestor1234", "Gil", Perfil.GESTOR));
        reservas = reservasCom(reservaDAO);
        checkInOut = new CheckInCheckOutController(reservaDAO, cartaoDAO, null, sessao, api);
        maria = guardarCliente("Maria Silva", "PT123456");
        quarto = guardarQuarto(202, TipoQuarto.DUPLO);
    }

    private GestaoReservasController reservasCom(ReservaDAO dao) {
        return new GestaoReservasController(dao, clienteDAO, quartoDAO, servicoDAO, stockDAO, sessao, api);
    }

    private int criar(boolean comLugar) {
        int id = reservas.criarReserva(maria, quarto, hoje, hoje.plusDays(2), List.of(), List.of(),
                comLugar ? new PedidoEstacionamento("P02", "AA-00-AA") : null).reserva().getId();
        api.pedidos.clear();
        return id;
    }

    private EstadoReserva estado(int id) {
        return reservaDAO.procurarPorId(id).orElseThrow().getEstado();
    }

    @Test
    void apagarAReservaEliminaOTicket() {
        int id = criar(true);

        reservas.apagarReserva(id);

        assertTrue(reservaDAO.procurarPorId(id).isEmpty());
        assertTrue(api.tickets.isEmpty());
        assertTrue(api.pedidos.contains("DELETE"));
    }

    @Test
    void cancelarAReservaInutilizaOTicket() {
        int id = criar(true);

        reservas.cancelarReserva(id);

        assertEquals(EstadoReserva.CANCELADA, estado(id));
        assertFalse(api.tickets.get(0).ativo());
        assertEquals("AA-00-AA", api.tickets.get(0).matricula());
    }

    @Test
    void checkOutInutilizaOTicket() {
        int id = criar(true);
        checkInOut.fazerCheckIn(id);

        checkInOut.fazerCheckOut(id);

        assertEquals(EstadoReserva.CHECK_OUT, estado(id));
        assertFalse(api.tickets.get(0).ativo());
    }

    @Test
    void seAApiFalharNadaMuda() {
        for (String falha : List.of("GET ticket", "PUT", "DELETE")) {
            int id = criar(true);
            api.falhaEm = falha;
            if (!falha.equals("DELETE")) {
                assertThrows(ParkingApiException.class, () -> reservas.cancelarReserva(id));
            }
            if (!falha.equals("PUT")) {
                assertThrows(ParkingApiException.class, () -> reservas.apagarReserva(id));
            }
            assertEquals(EstadoReserva.PENDENTE, estado(id));
            assertTrue(api.tickets.get(0).ativo());
            api.falhaEm = "";
            reservas.apagarReserva(id);
        }
    }

    @Test
    void seAApiFalharOCheckOutNaoEFeito() {
        int id = criar(true);
        checkInOut.fazerCheckIn(id);
        api.falhaEm = "PUT";

        assertThrows(ParkingApiException.class, () -> checkInOut.fazerCheckOut(id));

        assertEquals(EstadoReserva.CHECK_IN, estado(id));
        assertTrue(reservaDAO.procurarPorId(id).orElseThrow().getCartao().isAtivo());
    }

    @Test
    void seAGravacaoFalharOTicketContinuaAtivo() {
        int id = criar(true);
        // Outro utilizador muda a reserva depois de ser lida: o cancelamento não pode ser gravado.
        ReservaDAO alteradaEntretanto = new ReservaDAOSQL() {
            @Override
            public Optional<Reserva> procurarPorId(int idReserva) {
                Optional<Reserva> lida = super.procurarPorId(idReserva);
                try {
                    bd.executar("UPDATE dbo.Reserva SET Estado = 'CANCELADA' WHERE IdReserva = " + idReserva);
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
                return lida;
            }
        };

        assertThrows(DAOException.class, () -> reservasCom(alteradaEntretanto).cancelarReserva(id));

        assertEquals(List.of("GET ticket"), api.pedidos);
        assertTrue(api.tickets.get(0).ativo());
    }

    @Test
    void seARespostaDaApiSePerderPodeRepetirSe() {
        int id = criar(true);
        api.perdeRespostaDoPut = true;
        assertThrows(ParkingApiException.class, () -> reservas.cancelarReserva(id));
        assertEquals(EstadoReserva.PENDENTE, estado(id));

        reservas.cancelarReserva(id);   // o ticket já está inutilizado: não volta a pedir

        assertEquals(EstadoReserva.CANCELADA, estado(id));
        assertFalse(api.tickets.get(0).ativo());
    }

    @Test
    void reservaCanceladaComTicketInutilizadoPodeSerApagada() {
        int id = criar(true);
        reservas.cancelarReserva(id);

        reservas.apagarReserva(id);   // a API não elimina tickets inutilizados

        assertTrue(reservaDAO.procurarPorId(id).isEmpty());
        assertFalse(api.pedidos.contains("DELETE"));
    }

    @Test
    void reservaComCheckInNaoSeApagaNemPerdeOTicket() {
        int id = criar(true);
        checkInOut.fazerCheckIn(id);

        assertThrows(DAOException.class, () -> reservas.apagarReserva(id));

        assertTrue(api.pedidos.isEmpty());
        assertTrue(api.tickets.get(0).ativo());
    }

    @Test
    void reservasSemTicketNaoChamamAApi() {
        api.falhaEm = "*";
        int cancelada = criar(false);
        reservas.cancelarReserva(cancelada);
        reservas.apagarReserva(cancelada);
        int terminada = criar(false);
        checkInOut.fazerCheckIn(terminada);
        checkInOut.fazerCheckOut(terminada);

        assertEquals(EstadoReserva.CHECK_OUT, estado(terminada));
        assertTrue(api.pedidos.isEmpty());
    }
}
