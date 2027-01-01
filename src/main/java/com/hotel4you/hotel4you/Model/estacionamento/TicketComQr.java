package com.hotel4you.hotel4you.Model.estacionamento;

/**
 * Ticket acompanhado do código QR.
 *
 * @param ticket dados do ticket
 * @param qr     imagem BMP do código QR
 */
public record TicketComQr(Ticket ticket, byte[] qr) {
}
