package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.EquipamentoDAOMemoria;
import com.hotel4you.hotel4you.DAO.QuartoDAOMemoria;
import com.hotel4you.hotel4you.DAO.SuplementoVistaDAO;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * S7-05: o ecrã de quartos lê os valores de todas as vistas de uma vez, para calcular o preço por noite
 * enquanto se escreve sem ir à base de dados a cada tecla.
 */
class GestaoQuartosSuplementosTest {

    /** Conta as leituras, para confirmar que é só uma. */
    private static final class SuplementosContados implements SuplementoVistaDAO {
        private final Map<Vista, BigDecimal> guardados = new EnumMap<>(Vista.class);
        private int leituras;

        @Override
        public Map<Vista, BigDecimal> listar() {
            leituras++;
            return new EnumMap<>(guardados);
        }

        @Override
        public void atualizar(Vista vista, BigDecimal valor) {
            guardados.put(vista, valor);
        }
    }

    private static GestaoQuartosController controller(SuplementoVistaDAO suplementos) {
        Sessao sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        return new GestaoQuartosController(new QuartoDAOMemoria(), new EquipamentoDAOMemoria(), suplementos, sessao);
    }

    @Test
    void todasAsVistasVemNumaSoLeituraComOValorGuardadoOuOInicial() {
        SuplementosContados suplementos = new SuplementosContados();
        suplementos.atualizar(Vista.MAR, new BigDecimal("25.00"));

        Map<Vista, BigDecimal> valores = controller(suplementos).consultarSuplementos();

        assertEquals(1, suplementos.leituras);
        assertEquals(Vista.values().length, valores.size());
        assertEquals(new BigDecimal("25.00"), valores.get(Vista.MAR));
        assertEquals(Vista.MONTANHA.getSuplemento(), valores.get(Vista.MONTANHA));
    }

    @Test
    void semBaseDeDadosDasVistasUsaOsValoresIniciais() {
        Map<Vista, BigDecimal> valores = controller(null).consultarSuplementos();

        for (Vista vista : Vista.values()) {
            assertEquals(vista.getSuplemento(), valores.get(vista));
        }
    }
}
