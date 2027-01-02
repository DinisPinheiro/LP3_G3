package com.hotel4you.hotel4you.Model.estacionamento;

/**
 * S10-12: um ticket com o nome do cliente, para a consulta.
 *
 * @param ticket  ticket devolvido pela API
 * @param cliente nome do cliente, ou a identificação que vem no ticket se não for um cliente do hotel
 */
public record TicketCliente(Ticket ticket, String cliente) {
}
