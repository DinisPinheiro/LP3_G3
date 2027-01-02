package com.hotel4you.hotel4you.Model;

/**
 * S10-09: resultado da criação de uma reserva com pedido de estacionamento.
 *
 * @param reserva reserva guardada
 * @param qr      imagem do código QR do ticket, ou {@code null} se a reserva ficou sem lugar
 * @param aviso   porque a reserva ficou sem o lugar pedido, ou {@code null} se correu tudo bem
 */
public record ReservaCriada(Reserva reserva, byte[] qr, String aviso) {
}
