package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Servico;

import java.util.List;

/**
 * Acesso ao catálogo de serviços e extras. Implementação: {@link ServicoDAOSQL}.
 * <p>
 */
public interface ServicoDAO extends DAO<Servico> {

    /**
     * @return só os serviços e extras ativos (os que podem ser oferecidos ao cliente)
     * @throws DAOException se não for possível ler
     */
    List<Servico> listarAtivos();

    /**
     * Serviços e extras ligados a um local do hotel. S9-01: na base de dados o filtro é feito no
     * {@code WHERE}.
     *
     * @param codigo código do local (ex.: {@code SPA})
     * @return os serviços desse local
     * @throws DAOException se não for possível ler
     */
    default List<Servico> listarPorLocal(String codigo) {
        return listarTodos().stream()
                .filter(s -> s.temLocal() && s.getLocal().getCodigo().equals(codigo))
                .toList();
    }
}
