package com.hotel4you.hotel4you.API;

import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;

import java.util.List;
import java.util.UUID;

/**
 * Operações da API de estacionamento (enunciado v1.2). Todas lançam {@link ParkingApiException}.
 * É uma interface para os testes poderem usar uma API simulada.
 */
public interface ParkingApi {

    /** @return os lugares, com a ocupação na hora atual */
    List<Lugar> listarLugares();

    /** @return todos os tickets do hotel (com matrícula, sem código QR) */
    List<Ticket> listarTickets();

    /**
     * @param id identificador do ticket
     * @return o ticket (sem matrícula) e o código QR
     */
    TicketComQr consultarTicket(UUID id);

    /**
     * @param ticket dados do ticket a criar (o id é ignorado)
     * @return o ticket já com o id dado pela API e o código QR
     */
    TicketComQr criarTicket(Ticket ticket);

    /**
     * Atualiza um ticket; para o inutilizar envia-se {@code ativo = false}.
     *
     * @param ticket ticket completo, com id e matrícula
     */
    void atualizarTicket(Ticket ticket);

    /**
     * Elimina um ticket. A API recusa (406) eliminar um ticket já inutilizado.
     *
     * @param id identificador do ticket
     */
    void eliminarTicket(UUID id);
}
