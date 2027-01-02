package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ClienteDAOMemoria;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.OpcaoMenu;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-12: consulta dos tickets e dos lugares, com filtro por estado e permissões. */
class EstacionamentoControllerTest {

    private static final LocalDateTime INICIO = LocalDateTime.of(2027, 2, 10, 14, 0);

    private final ParkingApiSimulada api = new ParkingApiSimulada();
    private final Sessao sessao = new Sessao();
    private EstacionamentoController controller;

    @BeforeEach
    void preparar() {
        ClienteDAOMemoria clienteDAO = new ClienteDAOMemoria();
        Cliente maria = clienteDAO.inserir(new Cliente(0, "Maria Silva", "PT123456", "910000000"));
        api.tickets.add(ticket(String.valueOf(maria.getId()), "P01", true));
        api.tickets.add(ticket("desconhecido", "P02", false));
        controller = new EstacionamentoController(api, clienteDAO, sessao);
        entrarComo(Perfil.GESTOR);
    }

    private static Ticket ticket(String cliente, String lugar, boolean ativo) {
        return new Ticket(UUID.randomUUID(), cliente, "AA-00-AA", INICIO, INICIO.plusDays(2), lugar, ativo);
    }

    private void entrarComo(Perfil perfil) {
        sessao.iniciar(Utilizador.novo("utilizador", "password123", "Ana", perfil));
    }

    private List<String> lugares(Boolean ativos) {
        return controller.consultarTickets(ativos).stream().map(t -> t.ticket().lugar()).toList();
    }

    @Test
    void filtraPorEstado() {
        assertEquals(List.of("P01", "P02"), lugares(null));
        assertEquals(List.of("P01"), lugares(true));
        assertEquals(List.of("P02"), lugares(false));
    }

    @Test
    void mostraONomeDoClienteOuAIdentificacaoDoTicket() {
        assertEquals("Maria Silva", controller.consultarTickets(true).get(0).cliente());
        assertEquals("desconhecido", controller.consultarTickets(false).get(0).cliente());
    }

    @Test
    void mostraAOcupacaoDos10Lugares() {
        api.ocupadoAgora = "P04";

        assertEquals(10, controller.consultarLugares().size());
        assertTrue(controller.consultarLugares().get(3).ocupado());
    }

    @Test
    void soOGestorEOsFuncionariosDoHotelTemAcesso() {
        for (Perfil perfil : Perfil.values()) {
            entrarComo(perfil);
            boolean permitido = perfil == Perfil.GESTOR || perfil == Perfil.RECECIONISTA || perfil == Perfil.FUNCIONARIO;
            assertEquals(permitido, OpcaoMenu.CONSULTAR_ESTACIONAMENTO.permite(perfil), perfil.name());
            if (permitido) {
                assertFalse(controller.consultarTickets(null).isEmpty());
            } else {
                assertThrows(SecurityException.class, () -> controller.consultarTickets(null));
                assertThrows(SecurityException.class, () -> controller.consultarLugares());
            }
        }
    }
}
