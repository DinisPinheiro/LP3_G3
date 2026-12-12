package com.hotel4you.hotel4you.Model;

import java.util.List;
import java.util.Objects;

/**
 * Produto de uma encomenda que tem o mesmo nome de um produto que já está em stock, mas só de outros
 * fornecedores (S9-06). Quem aprova o ficheiro decide se é o mesmo produto (produto mestre, em que o
 * stock passa a ter a quantidade de cada fornecedor) ou um produto diferente (fica um produto à parte).
 * A deteção nunca apaga nem substitui o produto que já existe.
 *
 * @param descricao             descrição do produto no ficheiro
 * @param fornecedoresExistentes nomes dos fornecedores que já têm este produto em stock
 */
public record ProdutoCoincidente(String descricao, List<String> fornecedoresExistentes) {

    /**
     * @throws NullPointerException se algum valor for nulo
     */
    public ProdutoCoincidente {
        Objects.requireNonNull(descricao, "A descrição é obrigatória.");
        fornecedoresExistentes = List.copyOf(Objects.requireNonNull(fornecedoresExistentes));
    }
}
