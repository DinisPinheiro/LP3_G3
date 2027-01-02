package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ClienteDAOMemoria;
import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.QuartoDAOMemoria;
import com.hotel4you.hotel4you.DAO.ReservaDAOMemoria;
import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.DAO.StockDAOMemoria;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.ReservaCriada;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import com.hotel4you.hotel4you.Model.estacionamento.Estacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.LugarDisponivel;
import com.hotel4you.hotel4you.Model.estacionamento.PedidoEstacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S10-08 e S10-09: lugares e ticket na criação da reserva, com a API simulada. */
class ReservaComEstacionamentoTest {

    private final LocalDate entrada = LocalDate.now().plusDays(10);
    private final LocalDate saida = entrada.plusDays(3);   // 3 noites
    private final PedidoEstacionamento pedido = new PedidoEstacionamento("P02", "AA-00-AA");

    private final ParkingApiSimulada api = new ParkingApiSimulada();
    private boolean gravacaoFalha;
    private ReservaDAOMemoria reservaDAO;
    private Sessao sessao;
    private GestaoReservasController controller;
    private Cliente maria;
    private Quarto quarto;

    @BeforeEach
    void preparar() {
        reservaDAO = new ReservaDAOMemoria() {
            @Override
            public Reserva inserir(Reserva reserva) {
                if (gravacaoFalha) {
                    throw new DAOException("Não foi possível guardar a reserva.");
                }
                return super.inserir(reserva);
            }
        };
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Ana", Perfil.RECECIONISTA));
        ClienteDAOMemoria clienteDAO = new ClienteDAOMemoria();
        QuartoDAOMemoria quartoDAO = new QuartoDAOMemoria();
        controller = new GestaoReservasController(reservaDAO, clienteDAO, quartoDAO, new ServicoDAOMemoria(),
                new StockDAOMemoria(), sessao, api);
        maria = clienteDAO.inserir(new Cliente(0, "Maria Silva", "PT123456", "910000000"));
        quarto = quartoDAO.inserir(new Quarto(0, 202, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.MAR, true));
    }

    private ReservaCriada criar(PedidoEstacionamento estacionamento) {
        return controller.criarReserva(maria, quarto, entrada, saida, List.of(), List.of(), estacionamento);
    }

    private static void assertValor(String esperado, BigDecimal obtido) {
        assertEquals(0, new BigDecimal(esperado).compareTo(obtido), "esperado " + esperado + ", obtido " + obtido);
    }

    @Test
    void mostraOs10LugaresComEstadoEValor() {
        criar(pedido);

        List<LugarDisponivel> lugares = controller.consultarLugares(entrada, saida);

        assertEquals(10, lugares.size());
        assertEquals(List.of("P02"), lugares.stream().filter(l -> !l.livre()).map(l -> l.lugar().codigo()).toList());
        assertValor("9.99", lugares.get(0).lugar().preco());
    }

    @Test
    void reservaParaHojeUsaAOcupacaoAtual() {
        LocalDate hoje = LocalDate.now();
        api.ocupadoAgora = "P03";

        assertFalse(controller.consultarLugares(hoje, hoje.plusDays(1)).get(2).livre());
        assertTrue(controller.consultarLugares(entrada, saida).get(2).livre());
    }

    @Test
    void soARececaoConsultaOsLugares() {
        sessao.iniciar(Utilizador.novo("fornecedor", "fornecedor123", "Rui", Perfil.FORNECEDOR));

        assertThrows(SecurityException.class, () -> controller.consultarLugares(entrada, saida));
    }

    @Test
    void criaOTicketComOsDadosDaReservaEGuardaOId() {
        ReservaCriada criada = criar(pedido);

        Ticket ticket = api.tickets.get(0);
        assertEquals(ticket.id(), criada.reserva().getTicketEstacionamento());
        assertEquals(String.valueOf(maria.getId()), ticket.clienteId());
        assertEquals("AA-00-AA", ticket.matricula());
        assertEquals("P02", ticket.lugar());
        assertEquals(Estacionamento.inicio(entrada), ticket.inicio());
        assertEquals(Estacionamento.fim(saida), ticket.fim());
        assertTrue(ticket.ativo());
        assertArrayEquals(ParkingApiSimulada.QR, criada.qr());
        assertNull(criada.aviso());
    }

    @Test
    void oTotalIncluiOEstacionamentoVezesAsNoites() {
        BigDecimal semLugar = controller.estimarValor(quarto, entrada, saida);
        BigDecimal estimado = controller.estimarValor(quarto, entrada, saida, List.of(), api.listarLugares().get(1));

        BigDecimal total = criar(pedido).reserva().calcularTotal();

        assertValor("29.97", total.subtract(semLugar));   // 3 x 9,99
        assertValor(estimado.toPlainString(), total);
    }

    @Test
    void semEstacionamentoNaoHaPedidosAApi() {
        ReservaCriada criada = criar(null);

        assertNull(criada.reserva().getTicketEstacionamento());
        assertNull(criada.qr());
        assertTrue(api.pedidos.isEmpty());
    }

    @Test
    void seAApiFalharAReservaFicaSemLugarEComAviso() {
        for (String falha : List.of("GET park", "POST")) {
            api.falhaEm = falha;
            ReservaCriada criada = criar(pedido);

            assertTrue(criada.reserva().getId() > 0);
            assertNull(criada.reserva().getTicketEstacionamento());
            assertValor("0", criada.reserva().getValorEstacionamento());
            assertNotNull(criada.aviso());
            reservaDAO.remover(criada.reserva().getId());
        }
    }

    @Test
    void seOTicketIdNaoVierAReservaFicaSemLugarEComAviso() {
        api.semTicketId = true;

        ReservaCriada criada = criar(pedido);

        assertTrue(criada.reserva().getId() > 0);
        assertNull(criada.reserva().getTicketEstacionamento());
        assertValor("0", criada.reserva().getValorEstacionamento());
        assertNull(criada.qr());
        assertTrue(criada.aviso().contains("ticket ID"));
    }

    @Test
    void seAGravacaoFalharOTicketEEliminado() {
        gravacaoFalha = true;

        assertThrows(DAOException.class, () -> criar(pedido));

        assertTrue(api.pedidos.contains("POST"));
        assertTrue(api.tickets.isEmpty());
    }

    @Test
    void lugarEntretantoOcupadoNaoCriaNada() {
        api.tickets.add(new Ticket(java.util.UUID.randomUUID(), "9", "BB-11-BB", Estacionamento.inicio(entrada),
                Estacionamento.fim(saida), "P02", true));

        assertThrows(IllegalArgumentException.class, () -> criar(pedido));

        assertTrue(reservaDAO.listarTodos().isEmpty());
        assertEquals(1, api.tickets.size());
    }
}
