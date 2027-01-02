package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.API.ParkingApiException;
import com.hotel4you.hotel4you.API.ParkingApiException.Motivo;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;

import java.util.Optional;
import java.util.UUID;

/**
 * S10-11: o ticket de estacionamento acompanha a reserva. No cancelamento e no check-out é inutilizado e, ao
 * apagar a reserva, é eliminado. Partilhado pelos controllers de reservas e de check-out.
 * <p>
 * A API não deixa voltar atrás: um ticket inutilizado não se reativa nem se elimina. Por isso estes métodos só
 * procuram o ticket e devolvem a ação, que o DAO corre no fim da transação, antes do commit. Se a API falhar, a
 * reserva não muda; se a gravação falhar, a API não chega a ser chamada. Uma reserva sem ticket nunca chama a API.
 */
final class CicloTicket {

    private final ParkingApi parking;

    /** @param parking API de estacionamento; pode ser {@code null} se nenhuma reserva tiver ticket */
    CicloTicket(ParkingApi parking) {
        this.parking = parking;
    }

    /**
     * @param reserva reserva a cancelar ou a fazer check-out
     * @return ação que inutiliza o ticket; não faz nada se não houver ticket ativo
     * @throws ParkingApiException se a API falhar ao procurar o ticket
     */
    Runnable inutilizar(Reserva reserva) {
        Optional<Ticket> ativo = procurarAtivo(reserva.getTicketEstacionamento());
        return () -> ativo.ifPresent(ticket -> parking.atualizarTicket(ticket.comEstado(false)));
    }

    /**
     * @param reserva reserva a apagar
     * @return ação que elimina o ticket; não faz nada se não houver ticket ativo (a API não elimina os
     *         inutilizados, como os das reservas canceladas)
     * @throws ParkingApiException se a API falhar ao procurar o ticket
     */
    Runnable eliminar(Reserva reserva) {
        Optional<Ticket> ativo = procurarAtivo(reserva.getTicketEstacionamento());
        return () -> ativo.ifPresent(ticket -> parking.eliminarTicket(ticket.id()));
    }

    /** O ticket, se existir e estiver ativo. Vem da lista porque só ela traz a matrícula, pedida no PUT. */
    private Optional<Ticket> procurarAtivo(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return exigir(parking).listarTickets().stream().filter(t -> id.equals(t.id()) && t.ativo()).findFirst();
    }

    /**
     * @param parking API a usar
     * @return a mesma API
     * @throws ParkingApiException se não houver API configurada
     */
    static ParkingApi exigir(ParkingApi parking) {
        if (parking == null) {
            throw new ParkingApiException(Motivo.CONFIGURACAO, "O estacionamento não está configurado.", null);
        }
        return parking;
    }
}
