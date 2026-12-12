package com.hotel4you.hotel4you.Model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Parte do stock de um produto que veio de um fornecedor (S9-06).
 * <p>
 * Quando dois fornecedores enviam o mesmo artigo, o produto (o produto mestre) continua a ser um só e
 * guarda a quantidade, o último preço unitário e a última taxa de cada fornecedor, para a origem do stock
 * não se perder. A soma das quantidades é o stock real do produto.
 *
 * @param fornecedor      fornecedor que entregou o material
 * @param quantidade      quantidade deste fornecedor ainda em stock, não negativa
 * @param precoUnitario   último preço unitário (sem imposto) deste fornecedor, ou {@code null} se não se sabe
 * @param unidadePreco    unidade a que o preço se refere (ex.: "cx"), ou {@code null}
 * @param taxaPercentagem última taxa de imposto deste fornecedor em percentagem, ou {@code null}
 */
public record StockFornecedor(Fornecedor fornecedor, int quantidade, BigDecimal precoUnitario,
                              String unidadePreco, Integer taxaPercentagem) {

    /**
     * @throws NullPointerException     se o fornecedor for nulo
     * @throws IllegalArgumentException se a quantidade for negativa
     */
    public StockFornecedor {
        Objects.requireNonNull(fornecedor, "O fornecedor é obrigatório.");
        if (quantidade < 0) {
            throw new IllegalArgumentException("A quantidade de um fornecedor não pode ser negativa.");
        }
    }
}
