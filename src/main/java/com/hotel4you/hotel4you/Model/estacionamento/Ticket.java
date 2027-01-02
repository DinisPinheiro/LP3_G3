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

    /**
     * S10-08: um ticket só ocupa o lugar se estiver ativo e se as suas datas se cruzarem com o período. Um
     * ticket que acaba à hora em que o período começa não o ocupa.
     *
     * @param de  início do período
     * @param ate fim do período
     * @return {@code true} se o lugar está ocupado por este ticket nesse período
     */
    public boolean ocupa(LocalDateTime de, LocalDateTime ate) {
        return ativo && inicio.isBefore(ate) && fim.isAfter(de);
    }

    /**
     * @param novoEstado {@code false} para inutilizar o ticket, {@code true} para o voltar a ativar
     * @return o mesmo ticket com o estado indicado
     */
    public Ticket comEstado(boolean novoEstado) {
        return new Ticket(id, clienteId, matricula, inicio, fim, lugar, novoEstado);
    }
}
