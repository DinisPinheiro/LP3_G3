package com.hotel4you.hotel4you.Model.estacionamento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Regras do estacionamento: horas do ticket, disponibilidade dos lugares, valor e filtro por estado. */
public final class Estacionamento {

    /** Fuso das datas da API. */
    public static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");
    /** Hora a que o lugar fica reservado no dia de entrada. */
    public static final LocalTime HORA_ENTRADA = LocalTime.of(14, 0);
    /** Hora a que o lugar fica livre no dia de saída (antes da entrada do cliente seguinte). */
    public static final LocalTime HORA_SAIDA = LocalTime.of(12, 0);

    private Estacionamento() {
    }

    /**
     * @param entrada dia de entrada da reserva
     * @return início do ticket, em hora de Lisboa
     */
    public static LocalDateTime inicio(LocalDate entrada) {
        return entrada.atTime(HORA_ENTRADA);
    }

    /**
     * @param saida dia de saída da reserva
     * @return fim do ticket, em hora de Lisboa
     */
    public static LocalDateTime fim(LocalDate saida) {
        return saida.atTime(HORA_SAIDA);
    }

    /**
     * S10-08: estado de cada lugar no período de uma reserva. Um lugar está livre se nenhum ticket ativo se
     * cruzar com o período. Se a reserva começar hoje, conta também a ocupação atual do {@code GET park}, que
     * não serve para datas futuras.
     *
     * @param lugares lugares de {@code GET park}
     * @param tickets tickets de {@code GET ticket}
     * @param entrada dia de entrada
     * @param saida   dia de saída
     * @param hoje    dia de hoje em Lisboa
     * @return todos os lugares, pela ordem da API, com o estado
     */
    public static List<LugarDisponivel> disponibilidade(List<Lugar> lugares, List<Ticket> tickets,
                                                        LocalDate entrada, LocalDate saida, LocalDate hoje) {
        List<LugarDisponivel> resultado = new ArrayList<>();
        for (Lugar lugar : lugares) {
            boolean ocupado = entrada.equals(hoje) && lugar.ocupado();
            for (Ticket ticket : tickets) {
                if (ticket.lugar().equals(lugar.codigo()) && ticket.ocupa(inicio(entrada), fim(saida))) {
                    ocupado = true;
                }
            }
            resultado.add(new LugarDisponivel(lugar, !ocupado));
        }
        return resultado;
    }

    /**
     * @param lugar  lugar escolhido, ou {@code null} sem estacionamento
     * @param noites noites da reserva
     * @return valor por noite do lugar vezes as noites (0 sem estacionamento)
     */
    public static BigDecimal valor(Lugar lugar, long noites) {
        return lugar == null ? BigDecimal.ZERO : lugar.preco().multiply(BigDecimal.valueOf(noites));
    }

    /**
     * S10-12: filtra os tickets pelo estado.
     *
     * @param tickets tickets a filtrar
     * @param ativos  {@code true} só os ativos, {@code false} só os inativos, {@code null} todos
     * @return os tickets com esse estado, pela mesma ordem
     */
    public static List<Ticket> filtrar(List<Ticket> tickets, Boolean ativos) {
        return tickets.stream().filter(t -> ativos == null || t.ativo() == ativos).toList();
    }
}
