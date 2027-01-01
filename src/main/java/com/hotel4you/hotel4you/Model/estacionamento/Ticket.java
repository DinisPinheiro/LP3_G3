package com.hotel4you.hotel4you.Model.estacionamento;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Ticket de estacionamento. Os dados vêm sempre da API.
 *
 * @param id        identificador, ou {@code null} se ainda não existe ou a resposta não o traz
 * @param clienteId identificação do cliente
 * @param matricula matrícula, ou {@code null} se a resposta não a traz ({@code GET ticket/{id}})
 * @param inicio    início, em hora de Lisboa
 * @param fim       fim, em hora de Lisboa
 * @param lugar     código do lugar
 * @param ativo     {@code false} se foi inutilizado
 */
public record Ticket(UUID id, String clienteId, String matricula, LocalDateTime inicio, LocalDateTime fim,
        String lugar, boolean ativo) {
}
