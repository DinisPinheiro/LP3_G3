package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;

import java.util.List;
import java.util.Optional;

/**
 * Acesso às sugestões e queixas dos clientes (S8-02), guardadas na tabela {@code dbo.SugestaoReclamacao}.
 */
public interface SugestaoQueixaDAO {

    /**
     * Guarda uma sugestão ou queixa nova.
     *
     * @param sugestao sugestão ou queixa ainda sem id
     * @return a mesma, já com o id dado pela base de dados
     * @throws DAOException se não for possível guardar
     */
    SugestaoQueixa inserir(SugestaoQueixa sugestao);

    /**
     * @param id identificador
     * @return a sugestão ou queixa, ou vazio se não existir
     * @throws DAOException se não for possível ler
     */
    Optional<SugestaoQueixa> procurarPorId(int id);

    /**
     * Lista as sugestões e queixas, das mais recentes para as mais antigas, filtradas por tipo e estado.
     *
     * @param tipo   tipo a mostrar, ou {@code null} para todos
     * @param estado estado a mostrar, ou {@code null} para todos
     * @return as que correspondem aos filtros
     * @throws DAOException se não for possível ler
     */
    List<SugestaoQueixa> listar(TipoSugestao tipo, EstadoSugestao estado);

    /**
     * Guarda o estado e, se estiver tratada, quando e quem a tratou.
     *
     * @param sugestao sugestão ou queixa já guardada
     * @throws DAOException se não existir ou não for possível guardar
     */
    void atualizarEstado(SugestaoQueixa sugestao);
}
