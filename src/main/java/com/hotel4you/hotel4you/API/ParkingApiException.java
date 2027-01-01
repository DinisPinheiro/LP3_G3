package com.hotel4you.hotel4you.API;

/** Falha num pedido à API de estacionamento, com uma mensagem que pode ser mostrada ao utilizador. */
public class ParkingApiException extends RuntimeException {

    /** Porque falhou o pedido. */
    public enum Motivo {
        CONFIGURACAO, AUTENTICACAO, INDISPONIVEL, TEMPO_EXCEDIDO, RECUSADO, RESPOSTA_INVALIDA
    }

    private final Motivo motivo;

    /**
     * @param motivo   tipo de falha
     * @param mensagem mensagem para o utilizador
     * @param causa    erro original, ou {@code null}
     */
    public ParkingApiException(Motivo motivo, String mensagem, Throwable causa) {
        super(mensagem, causa);
        this.motivo = motivo;
    }

    /** @return o tipo de falha */
    public Motivo getMotivo() {
        return motivo;
    }
}
