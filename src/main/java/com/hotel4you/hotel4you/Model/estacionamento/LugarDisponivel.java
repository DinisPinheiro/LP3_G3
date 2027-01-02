package com.hotel4you.hotel4you.Model.estacionamento;

/**
 * S10-08: um lugar e o seu estado no período de uma reserva.
 *
 * @param lugar lugar devolvido pela API
 * @param livre {@code true} se pode ser reservado nesse período
 */
public record LugarDisponivel(Lugar lugar, boolean livre) {
}
