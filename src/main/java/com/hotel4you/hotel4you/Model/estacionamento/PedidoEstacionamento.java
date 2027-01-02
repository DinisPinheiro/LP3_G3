package com.hotel4you.hotel4you.Model.estacionamento;

import com.hotel4you.hotel4you.Utils.Utils;

/**
 * S10-09: o que se pede para reservar um lugar. O cliente e as datas vêm da reserva.
 *
 * @param lugar     código do lugar escolhido
 * @param matricula matrícula da viatura (fica guardada em maiúsculas)
 */
public record PedidoEstacionamento(String lugar, String matricula) {

    /**
     * @throws IllegalArgumentException se faltar o lugar ou a matrícula não for válida
     */
    public PedidoEstacionamento {
        if (!Utils.estaPreenchido(lugar)) {
            throw new IllegalArgumentException("Escolha um lugar de estacionamento.");
        }
        matricula = Utils.converterMatricula(matricula).orElseThrow(() -> new IllegalArgumentException(
                "Matrícula inválida. Use só letras, números e hífenes (ex.: AA-00-AA)."));
    }
}
