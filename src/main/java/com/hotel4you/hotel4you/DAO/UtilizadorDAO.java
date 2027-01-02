package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.FuncionarioComCartao;
import com.hotel4you.hotel4you.Model.Utilizador;

import java.util.Optional;

/**
 * Acesso aos utilizadores guardados (RF: todos os utilizadores são guardados em sistema
 * e podem ser consultados a qualquer momento).
 */
public interface UtilizadorDAO extends DAO<Utilizador> {

    /**
     * @param username nome de utilizador (sem distinguir maiúsculas de minúsculas)
     * @return o utilizador, ou vazio se não existir
     * @throws DAOException se não for possível ler
     */
    Optional<Utilizador> procurarPorUsername(String username);

    /**
     * Procura um utilizador ativo pelo username (usado no login). S9-01: o filtro de ativos é feito na
     * base de dados ({@code WHERE Ativo = 1}), não no código.
     *
     * @param username username a procurar (não distingue maiúsculas de minúsculas)
     * @return o utilizador, se existir e estiver ativo
     * @throws DAOException se não for possível ler
     */
    Optional<Utilizador> procurarAtivoPorUsername(String username);

    /**
     * Procura a conta ativa de um fornecedor pelo código do fornecedor (S10-04: o fornecedor entra com o
     * seu código).
     *
     * @param codigo código do fornecedor (não distingue maiúsculas de minúsculas)
     * @return a conta, se o fornecedor existir, tiver conta e esta estiver ativa
     * @throws DAOException se não for possível ler
     */
    Optional<Utilizador> procurarAtivoPorCodigoFornecedor(String codigo);

    /**
     * Lista os utilizadores, cada um com o seu cartão (S9-01: numa só consulta, com {@code JOIN}). Os
     * gestores partilham os cartões mestre 1 e 2; os outros funcionários têm o seu próprio cartão.
     *
     * @return os utilizadores com os cartões, pela ordem do id
     * @throws DAOException se não for possível ler
     */
    java.util.List<FuncionarioComCartao> listarComCartoes();
}