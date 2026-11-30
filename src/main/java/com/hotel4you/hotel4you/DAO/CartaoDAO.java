package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Acesso aos cartões magnéticos guardados (tabela {@code dbo.CartaoMagnetico}).
 */
public interface CartaoDAO extends DAO<CartaoMagnetico> {

    /** Primeiro número usado nos cartões entregues aos clientes (os mais baixos são do arranque/mestre). */
    int PRIMEIRO_NUMERO_CLIENTE = 1001;

    /** Os cartões dos gestores são só o 1 e o 2. */
    int ULTIMO_NUMERO_MESTRE = 2;

    /** Os cartões dos funcionários (não gestores) usam os números de 201 a 999. */
    int PRIMEIRO_NUMERO_FUNCIONARIO = 201;
    int ULTIMO_NUMERO_FUNCIONARIO = 999;

    @Override
    CartaoMagnetico inserir(CartaoMagnetico cartao);

    @Override
    void atualizar(CartaoMagnetico cartao);

    /**
     * @param numero número do cartão
     * @return o cartão, ou vazio se não existir
     * @throws DAOException se não for possível ler
     */
    Optional<CartaoMagnetico> procurarPorNumero(int numero);

    /**
     * Devolve o próximo número de cartão livre: um a mais do que o maior já usado
     * (incluindo cartões desativados, para um número nunca ser reutilizado), e nunca
     * menor que {@link #PRIMEIRO_NUMERO_CLIENTE}.
     *
     * @return número que ainda não existe
     * @throws DAOException se não for possível ler
     */
    int proximoNumero();

    /**
     * Devolve o menor número livre entre 1 e {@link #ULTIMO_NUMERO_MESTRE}: o número do cartão do próximo
     * gestor (o primeiro gestor fica com o 1 e o segundo com o 2). Não há outros números para gestores.
     *
     * @return o número livre, ou 0 se o 1 e o 2 já estiverem atribuídos
     * @throws DAOException se não for possível ler
     */
    default int proximoNumeroMestre() {
        return primeiroLivre(1, ULTIMO_NUMERO_MESTRE);
    }

    /**
     * Devolve o menor número livre entre {@link #PRIMEIRO_NUMERO_FUNCIONARIO} e
     * {@link #ULTIMO_NUMERO_FUNCIONARIO}: o número do cartão do próximo funcionário (não gestor).
     *
     * @return número que ainda não existe
     * @throws DAOException se não for possível ler ou se todos os números dessa gama já estiverem ocupados
     */
    default int proximoNumeroFuncionario() {
        int numero = primeiroLivre(PRIMEIRO_NUMERO_FUNCIONARIO, ULTIMO_NUMERO_FUNCIONARIO);
        if (numero == 0) {
            throw new DAOException("Já não há números livres para cartões de funcionário ("
                    + PRIMEIRO_NUMERO_FUNCIONARIO + " a " + ULTIMO_NUMERO_FUNCIONARIO + ").");
        }
        return numero;
    }

    /** Menor número livre da gama {@code [de, ate]}, ou 0 se estiver toda ocupada. */
    private int primeiroLivre(int de, int ate) {
        Set<Integer> usados = new HashSet<>();
        for (CartaoMagnetico cartao : listarTodos()) {
            usados.add(cartao.getNumero());
        }
        for (int numero = de; numero <= ate; numero++) {
            if (!usados.contains(numero)) {
                return numero;
            }
        }
        return 0;
    }
}