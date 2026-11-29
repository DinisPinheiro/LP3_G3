package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Persistência dos valores das vistas (S7-04): ler e atualizar o suplemento de cada vista no
 * {@link SuplementoVistaDAOSQL}.
 */
class SuplementoVistaDAOSQLTest extends PersistenciaBase {

    private final SuplementoVistaDAO suplementoDAO = new SuplementoVistaDAOSQL();

    @Test
    void listarDevolveOsValoresEmVigorDeTodasAsVistas() {
        Map<Vista, BigDecimal> valores = suplementoDAO.listar();

        assertEquals(Vista.values().length, valores.size());
        assertValor("0", valores.get(Vista.NENHUMA));
        assertValor("20.00", valores.get(Vista.MAR));
        assertValor("15.00", valores.get(Vista.MONTANHA));
    }

    @Test
    void atualizarGuardaOValorDaVistaSemMudarAsOutras() {
        suplementoDAO.atualizar(Vista.MAR, new BigDecimal("27.50"));

        Map<Vista, BigDecimal> valores = suplementoDAO.listar();
        assertValor("27.50", valores.get(Vista.MAR));
        assertValor("15.00", valores.get(Vista.MONTANHA));
    }

    @Test
    void vistaQueAindaNaoEstavaNaTabelaEInseridaAoAtualizar() throws SQLException {
        bd.executar("DELETE FROM dbo.SuplementoVista WHERE Vista = 'MONTANHA'");

        suplementoDAO.atualizar(Vista.MONTANHA, new BigDecimal("18.00"));

        assertValor("18.00", suplementoDAO.listar().get(Vista.MONTANHA));
    }

    @Test
    void valoresQueABaseDeDadosNaoAceitaNaoSaoGuardados() {
        assertThrows(DAOException.class, () -> suplementoDAO.atualizar(Vista.MAR, new BigDecimal("-1.00")));
        assertThrows(DAOException.class, () -> suplementoDAO.atualizar(Vista.NENHUMA, new BigDecimal("5.00")));

        assertValor("20.00", suplementoDAO.listar().get(Vista.MAR));
        assertValor("0", suplementoDAO.listar().get(Vista.NENHUMA));
    }
}
