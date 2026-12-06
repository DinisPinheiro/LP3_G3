package com.hotel4you.hotel4you.Model;

/**
 * Uma diferença entre a ficha atual do fornecedor e os dados de um ficheiro importado (S8-04).
 * Serve para mostrar ao fornecedor o que vai mudar antes de ele confirmar a atualização.
 *
 * @param campo nome do campo da ficha, por exemplo {@code "Morada"}
 * @param antes valor atual na ficha (vazio se ainda não estava preenchido)
 * @param depois valor que vem no ficheiro (vazio se o ficheiro não o traz)
 */
public record AlteracaoFicha(String campo, String antes, String depois) {
}
