package com.hotel4you.hotel4you.Model.estacionamento;

import java.math.BigDecimal;

/**
 * Lugar de estacionamento devolvido por {@code GET park}. Não é guardado localmente.
 *
 * @param codigo   código do lugar (P01 a P10)
 * @param preco    valor por noite
 * @param interior {@code true} se é interior
 * @param ocupado  ocupação na data e hora atuais (não serve para datas futuras)
 */
public record Lugar(String codigo, BigDecimal preco, boolean interior, boolean ocupado) {
}
