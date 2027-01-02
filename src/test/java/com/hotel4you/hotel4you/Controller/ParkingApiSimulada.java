package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.API.ParkingApiException;
import com.hotel4you.hotel4you.API.ParkingApiException.Motivo;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** API de estacionamento em memória, com as regras da real: 10 lugares e um ticket inutilizado não se
 * elimina nem se reativa (confirmado na API real a 02/01/2027). */
public class ParkingApiSimulada implements ParkingApi {

    public static final byte[] QR = {1, 2, 3};

    public final List<Ticket> tickets = new ArrayList<>();
    /** Pedidos recebidos, pela ordem (ex.: "PUT"). */
    public final List<String> pedidos = new ArrayList<>();
    /** Se não for vazio, o pedido com este nome falha ("*" falham todos). */
    public String falhaEm = "";
    /** O PUT é feito, mas a resposta perde-se. */
    public boolean perdeRespostaDoPut;
    public boolean semTicketId;
    public String ocupadoAgora = "";

    private void pedido(String nome) {
        pedidos.add(nome);
        if (falhaEm.equals(nome) || falhaEm.equals("*")) {
            throw new ParkingApiException(Motivo.INDISPONIVEL, "A API de estacionamento está indisponível.", null);
        }
    }

    @Override
    public List<Lugar> listarLugares() {
        pedido("GET park");
        List<Lugar> lugares = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            String codigo = String.format("P%02d", i);
            lugares.add(new Lugar(codigo, new BigDecimal("9.99"), i <= 5, codigo.equals(ocupadoAgora)));
        }
        return lugares;
    }

    @Override
    public List<Ticket> listarTickets() {
        pedido("GET ticket");
        return List.copyOf(tickets);
    }

    @Override
    public TicketComQr consultarTicket(UUID id) {
        pedido("GET ticket/id");
        return new TicketComQr(procurar(id), QR);
    }

    @Override
    public TicketComQr criarTicket(Ticket t) {
        pedido("POST");
        if (semTicketId) {
            return new TicketComQr(t, QR);
        }
        Ticket criado = new Ticket(UUID.randomUUID(), t.clienteId(), t.matricula(), t.inicio(), t.fim(), t.lugar(),
                t.ativo());
        tickets.add(criado);
        return new TicketComQr(criado, QR);
    }

    @Override
    public void atualizarTicket(Ticket ticket) {
        pedido("PUT");
        Ticket atual = procurar(ticket.id());
        if (atual.ativo()) {   // num ticket inutilizado, a API responde com sucesso mas não o reativa
            tickets.set(tickets.indexOf(atual), ticket);
        }
        if (perdeRespostaDoPut) {
            throw new ParkingApiException(Motivo.INDISPONIVEL, "A API de estacionamento não respondeu.", null);
        }
    }

    @Override
    public void eliminarTicket(UUID id) {
        pedido("DELETE");
        if (!procurar(id).ativo()) {
            throw new ParkingApiException(Motivo.RECUSADO, "Ticket cannot be deleted", null);
        }
        tickets.remove(procurar(id));
    }

    private Ticket procurar(UUID id) {
        return tickets.stream().filter(t -> t.id().equals(id)).findFirst().orElseThrow(
                () -> new ParkingApiException(Motivo.RECUSADO, "InvalidIdentification", null));
    }
}
