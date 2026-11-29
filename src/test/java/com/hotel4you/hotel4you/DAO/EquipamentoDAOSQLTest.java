package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Equipamento;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link Equipamento} (S7-04): inserir, obter, atualizar, listar e eliminar no
 * {@link EquipamentoDAOSQL}.
 */
class EquipamentoDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoEquipamento(Equipamento esperado, Equipamento obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getNome(), obtido.getNome());
    }

    @Test
    void inserirGuardaOEquipamentoEAtribuiOIdGeradoPelaBaseDeDados() {
        Equipamento cofre = equipamentoDAO.inserir(new Equipamento(0, "Cofre"));

        assertTrue(cofre.getId() > 0);
        assertMesmoEquipamento(cofre, equipamentoDAO.procurarPorId(cofre.getId()).orElseThrow());
    }

    @Test
    void obterEquipamentoQueNaoExisteDevolveVazio() {
        assertTrue(equipamentoDAO.procurarPorId(99).isEmpty());
    }

    @Test
    void atualizarGuardaONovoNome() {
        Equipamento cofre = equipamentoDAO.inserir(new Equipamento(0, "Cofre"));
        Equipamento tv = equipamentoDAO.inserir(new Equipamento(0, "TV"));

        equipamentoDAO.atualizar(new Equipamento(cofre.getId(), "Cofre digital"));

        assertEquals("Cofre digital", equipamentoDAO.procurarPorId(cofre.getId()).orElseThrow().getNome());
        assertMesmoEquipamento(tv, equipamentoDAO.procurarPorId(tv.getId()).orElseThrow());
    }

    @Test
    void listarTodosDevolveOsEquipamentosOrdenadosPeloNome() {
        Equipamento tv = equipamentoDAO.inserir(new Equipamento(0, "TV"));
        Equipamento ar = equipamentoDAO.inserir(new Equipamento(0, "Ar condicionado"));
        Equipamento cofre = equipamentoDAO.inserir(new Equipamento(0, "Cofre"));

        List<Equipamento> lista = equipamentoDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmoEquipamento(ar, lista.get(0));
        assertMesmoEquipamento(cofre, lista.get(1));
        assertMesmoEquipamento(tv, lista.get(2));
    }

    @Test
    void eliminarApagaSoOEquipamentoEscolhido() {
        Equipamento cofre = equipamentoDAO.inserir(new Equipamento(0, "Cofre"));
        Equipamento tv = equipamentoDAO.inserir(new Equipamento(0, "TV"));

        equipamentoDAO.remover(cofre.getId());

        assertTrue(equipamentoDAO.procurarPorId(cofre.getId()).isEmpty());
        assertEquals(1, equipamentoDAO.listarTodos().size());
        assertMesmoEquipamento(tv, equipamentoDAO.listarTodos().get(0));
    }

    @Test
    void nomeRepetidoNaoEGuardado() {
        equipamentoDAO.inserir(new Equipamento(0, "Cofre"));

        DAOException erro = assertThrows(DAOException.class,
                () -> equipamentoDAO.inserir(new Equipamento(0, "Cofre")));

        assertTrue(erro.getMessage().contains("Já existe o equipamento 'Cofre'"));
        assertEquals(1, equipamentoDAO.listarTodos().size());
    }

    @Test
    void atualizarEEliminarUmEquipamentoQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> equipamentoDAO.atualizar(new Equipamento(99, "Nada")));
        assertThrows(DAOException.class, () -> equipamentoDAO.remover(99));
    }

    @Test
    void equipamentoEmUsoNumQuartoNaoSePodeEliminar() {
        Equipamento cofre = equipamentoDAO.inserir(new Equipamento(0, "Cofre"));
        Quarto quarto = guardarQuarto(205, TipoQuarto.DUPLO);
        quarto.adicionarEquipamento(cofre);
        quartoDAO.atualizar(quarto);

        DAOException erro = assertThrows(DAOException.class, () -> equipamentoDAO.remover(cofre.getId()));

        assertTrue(erro.getMessage().contains("associado a quartos"));
        assertMesmoEquipamento(cofre, equipamentoDAO.procurarPorId(cofre.getId()).orElseThrow());
    }
}
