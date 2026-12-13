package com.hotel4you.hotel4you.Model;

/**
 * Um utilizador com os seus cartões, para a lista de funcionários (S6-06). Os gestores partilham os
 * cartões mestre 1 e 2; os outros funcionários têm um cartão próprio (ou nenhum, como o fornecedor).
 * <p>
 * S9-01: passou do controller para o model, porque é o {@code UtilizadorDAO} que a devolve, lida numa só
 * consulta com {@code JOIN}.
 *
 * @param funcionario   o utilizador
 * @param cartao        o cartão do funcionário (o mestre 1, no gestor), ou {@code null} se não tiver
 * @param segundoCartao o segundo cartão mestre do gestor, ou {@code null}
 */
public record FuncionarioComCartao(Utilizador funcionario, CartaoMagnetico cartao, CartaoMagnetico segundoCartao) {

    /**
     * @param funcionario o utilizador
     * @param cartao      o seu cartão, ou {@code null}
     */
    public FuncionarioComCartao(Utilizador funcionario, CartaoMagnetico cartao) {
        this(funcionario, cartao, null);
    }
}
