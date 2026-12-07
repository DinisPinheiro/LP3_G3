package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** {@link SugestaoQueixaDAO} em memória, para os testes dos controllers (S8-02). */
public class SugestaoQueixaDAOMemoria implements SugestaoQueixaDAO {

    private final List<SugestaoQueixa> guardadas = new ArrayList<>();
    private int proximoId = 1;

    @Override
    public SugestaoQueixa inserir(SugestaoQueixa sugestao) {
        sugestao.setId(proximoId++);
        guardadas.add(sugestao);
        return sugestao;
    }

    @Override
    public Optional<SugestaoQueixa> procurarPorId(int id) {
        return guardadas.stream().filter(s -> s.getId() == id).findFirst();
    }

    @Override
    public List<SugestaoQueixa> listar(TipoSugestao tipo, EstadoSugestao estado) {
        return guardadas.stream().filter(s -> s.corresponde(tipo, estado))
                .sorted(Comparator.comparing(SugestaoQueixa::getDataHora).thenComparing(SugestaoQueixa::getId)
                        .reversed())
                .toList();
    }

    @Override
    public void atualizarEstado(SugestaoQueixa sugestao) {
        if (procurarPorId(sugestao.getId()).isEmpty()) {
            throw new DAOException("A sugestão ou queixa n.º " + sugestao.getId() + " não existe.");
        }
    }
}
