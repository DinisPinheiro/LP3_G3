package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.FicheiroXsd;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link FicheiroXsd} (S7-04): guardar o XSD de um fornecedor e obter o mais recente, no
 * {@link XsdDAOSQL}.
 */
class XsdDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 20, 9, 0, 0);
    private final XsdDAO xsdDAO = new XsdDAOSQL();

    private FicheiroXsd xsd(Fornecedor fornecedor, String nome, String conteudo, LocalDateTime quando) {
        return new FicheiroXsd(0, fornecedor.getId(), nome, conteudo.getBytes(StandardCharsets.UTF_8), quando);
    }

    @Test
    void guardarAtribuiOIdEOXsdVoltaIgual() {
        Fornecedor fornecedor = guardarFornecedor("PT1");
        Utilizador gestor = guardarUtilizador("gestor", Perfil.GESTOR);

        FicheiroXsd guardado = xsdDAO.guardar(xsd(fornecedor, "f1.xsd", "<schema>ç</schema>", AGORA), gestor.getId());

        assertTrue(guardado.getId() > 0);
        FicheiroXsd lido = xsdDAO.obterAtual(fornecedor.getId()).orElseThrow();
        assertEquals(guardado.getId(), lido.getId());
        assertEquals(fornecedor.getId(), lido.getIdFornecedor());
        assertEquals("f1.xsd", lido.getNomeFicheiro());
        assertEquals(AGORA, lido.getDataImportacao());
        assertArrayEquals("<schema>ç</schema>".getBytes(StandardCharsets.UTF_8), lido.getConteudo());
    }

    @Test
    void obterAtualDevolveOXsdGuardadoMaisRecentemente() {
        Fornecedor fornecedor = guardarFornecedor("PT1");
        Utilizador gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        xsdDAO.guardar(xsd(fornecedor, "v1.xsd", "v1", AGORA), gestor.getId());
        FicheiroXsd segundo = xsdDAO.guardar(xsd(fornecedor, "v2.xsd", "v2", AGORA.plusDays(1)), gestor.getId());

        FicheiroXsd atual = xsdDAO.obterAtual(fornecedor.getId()).orElseThrow();

        assertEquals(segundo.getId(), atual.getId());
        assertEquals("v2.xsd", atual.getNomeFicheiro());
    }

    @Test
    void cadaFornecedorTemOSeuXsd() {
        Fornecedor a = guardarFornecedor("PT1");
        Fornecedor b = guardarFornecedor("PT2");
        Utilizador gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        xsdDAO.guardar(xsd(a, "a.xsd", "a", AGORA), gestor.getId());

        assertEquals("a.xsd", xsdDAO.obterAtual(a.getId()).orElseThrow().getNomeFicheiro());
        assertTrue(xsdDAO.obterAtual(b.getId()).isEmpty());
    }

    @Test
    void fornecedorSemXsdDevolveVazio() {
        assertTrue(xsdDAO.obterAtual(999).isEmpty());
    }

    @Test
    void xsdDeFornecedorOuUtilizadorQueNaoExistemNaoEGuardado() {
        Fornecedor fornecedor = guardarFornecedor("PT1");
        FicheiroXsd semFornecedor = new FicheiroXsd(0, 999, "x.xsd", new byte[]{1}, AGORA);

        assertThrows(DAOException.class, () -> xsdDAO.guardar(semFornecedor, 1));
        assertThrows(DAOException.class, () -> xsdDAO.guardar(xsd(fornecedor, "x.xsd", "x", AGORA), 999));
        assertTrue(xsdDAO.obterAtual(fornecedor.getId()).isEmpty());
    }
}
