package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.DAO.ClienteDAO;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.estacionamento.Estacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketCliente;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * S10-12: consulta dos tickets e dos lugares de estacionamento de todos os clientes. Só para o gestor e os
 * funcionários do hotel. Os dados vêm sempre da API; da base de dados só se lê o nome dos clientes.
 */
public class EstacionamentoController {

    private final ParkingApi parking;
    private final ClienteDAO clienteDAO;
    private final Sessao sessao;

    /**
     * @param parking    API de estacionamento
     * @param clienteDAO onde os clientes estão guardados
     * @param sessao     sessão com o utilizador autenticado
     */
    public EstacionamentoController(ParkingApi parking, ClienteDAO clienteDAO, Sessao sessao) {
        this.parking = Objects.requireNonNull(parking);
        this.clienteDAO = Objects.requireNonNull(clienteDAO);
        this.sessao = Objects.requireNonNull(sessao);
    }

    /**
     * @param ativos {@code true} só os ativos, {@code false} só os inativos, {@code null} todos
     * @return os tickets com esse estado e o nome do cliente
     * @throws SecurityException se o utilizador não for gestor nem funcionário do hotel
     * @throws com.hotel4you.hotel4you.API.ParkingApiException se a API falhar
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler os clientes
     */
    public List<TicketCliente> consultarTickets(Boolean ativos) {
        exigirAcesso();
        List<Ticket> tickets = Estacionamento.filtrar(parking.listarTickets(), ativos);
        if (tickets.isEmpty()) {
            return List.of();
        }
        Map<String, String> nomes = new HashMap<>();
        for (Cliente cliente : clienteDAO.listarTodos()) {
            nomes.put(String.valueOf(cliente.getId()), cliente.getNome());
        }
        return tickets.stream()
                .map(t -> new TicketCliente(t, nomes.getOrDefault(t.clienteId(), t.clienteId())))
                .toList();
    }

    /**
     * @return os lugares do hotel, com a ocupação neste momento
     * @throws SecurityException se o utilizador não for gestor nem funcionário do hotel
     * @throws com.hotel4you.hotel4you.API.ParkingApiException se a API falhar
     */
    public List<Lugar> consultarLugares() {
        exigirAcesso();
        return parking.listarLugares();
    }

    private void exigirAcesso() {
        Permissoes.exigirPerfil(sessao, "Apenas o gestor e os funcionários do hotel podem consultar o estacionamento.",
                Perfil.GESTOR, Perfil.RECECIONISTA, Perfil.FUNCIONARIO);
    }
}
