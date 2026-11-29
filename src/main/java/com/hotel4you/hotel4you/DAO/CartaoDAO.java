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

    /** Os cartões mestre (dos gestores) usam os números de 1 a 99. */
    int ULTIMO_NUMERO_MESTRE = 99;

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
     * Devolve o menor número livre entre 1 e {@link #ULTIMO_NUMERO_MESTRE}: o número do cartão mestre
     * do próximo gestor (o primeiro gestor fica com o 1, o segundo com o 2, e assim por diante).
     *
     * @return número que ainda não existe
     * @throws DAOException se não for possível ler ou se os números 1 a 99 já estiverem todos ocupados
     */
    default int proximoNumeroMestre() {
        return primeiroLivre(1, ULTIMO_NUMERO_MESTRE, "mestre");
    }

    /**
     * Devolve o menor número livre entre {@link #PRIMEIRO_NUMERO_FUNCIONARIO} e
     * {@link #ULTIMO_NUMERO_FUNCIONARIO}: o número do cartão do próximo funcionário (não gestor).
     *
     * @return número que ainda não existe
     * @throws DAOException se não for possível ler ou se todos os números dessa gama já estiverem ocupados
     */
    default int proximoNumeroFuncionario() {
        return primeiroLivre(PRIMEIRO_NUMERO_FUNCIONARIO, ULTIMO_NUMERO_FUNCIONARIO, "de funcionário");
    }

    /** Menor número livre da gama {@code [de, ate]}; usado pelos dois métodos acima. */
    private int primeiroLivre(int de, int ate, String tipo) {
        Set<Integer> usados = new HashSet<>();
        for (CartaoMagnetico cartao : listarTodos()) {
            usados.add(cartao.getNumero());
        }
        for (int numero = de; numero <= ate; numero++) {
            if (!usados.contains(numero)) {
                return numero;
            }
        }
        throw new DAOException("Já não há números livres para cartões " + tipo + " (" + de + " a " + ate + ").");
    }
}