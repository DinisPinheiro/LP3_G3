package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link Fornecedor} (S7-04): inserir, obter, atualizar, listar e eliminar no
 * {@link FornecedorDAOSQL}, incluindo a ligação opcional a uma conta de utilizador.
 */
class FornecedorDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoFornecedor(Fornecedor esperado, Fornecedor obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getNome(), obtido.getNome());
        assertEquals(esperado.getIdentificador(), obtido.getIdentificador());
        assertEquals(esperado.getContacto(), obtido.getContacto());
        assertEquals(esperado.getMorada(), obtido.getMorada());
        assertEquals(esperado.getCodigoPostal(), obtido.getCodigoPostal());
        assertEquals(esperado.getCidade(), obtido.getCidade());
        assertEquals(esperado.getIdUtilizador(), obtido.getIdUtilizador());
    }

    @Test
    void inserirGuardaOFornecedorEAtribuiOIdGeradoPelaBaseDeDados() {
        Fornecedor a = fornecedorDAO.inserir(new Fornecedor(0, "Têxteis do Norte", "PT500100200", "220000000",
                "Rua das Flores 10", "4000-001", "Porto", 0));
        Fornecedor b = fornecedorDAO.inserir(new Fornecedor(0, "Bebidas Lda", "PT500100300", "210000000"));

        assertTrue(a.getId() > 0);
        assertTrue(b.getId() > a.getId());
        assertMesmoFornecedor(a, fornecedorDAO.procurarPorId(a.getId()).orElseThrow());
        assertMesmoFornecedor(b, fornecedorDAO.procurarPorId(b.getId()).orElseThrow());
    }

    @Test
    void obterPorIdPorIdentificadorEPorUtilizadorDevolvemOMesmoFornecedor() {
        Utilizador conta = guardarUtilizador("fornecedor1", Perfil.FORNECEDOR);
        Fornecedor f = fornecedorDAO.inserir(new Fornecedor(0, "Têxteis do Norte", "PT500100200", "220000000",
                "", "", "", conta.getId()));

        assertMesmoFornecedor(f, fornecedorDAO.procurarPorId(f.getId()).orElseThrow());
        assertMesmoFornecedor(f, fornecedorDAO.procurarPorIdentificador("PT500100200").orElseThrow());
        assertMesmoFornecedor(f, fornecedorDAO.procurarPorIdentificador("  PT500100200 ").orElseThrow());
        assertMesmoFornecedor(f, fornecedorDAO.procurarPorUtilizador(conta.getId()).orElseThrow());
        assertTrue(f.temConta());
    }

    @Test
    void fornecedorSemContaFicaSemUtilizador() {
        Fornecedor f = guardarFornecedor("PT1");

        Fornecedor lido = fornecedorDAO.procurarPorId(f.getId()).orElseThrow();

        assertFalse(lido.temConta());
    }

    @Test
    void obterFornecedorQueNaoExisteDevolveVazio() {
        guardarFornecedor("PT1");

        assertTrue(fornecedorDAO.procurarPorId(999).isEmpty());
        assertTrue(fornecedorDAO.procurarPorIdentificador("XX").isEmpty());
        assertTrue(fornecedorDAO.procurarPorIdentificador(null).isEmpty());
        assertTrue(fornecedorDAO.procurarPorUtilizador(999).isEmpty());
    }

    @Test
    void atualizarGuardaOsNovosDadosSemMudarOsOutrosFornecedores() {
        Fornecedor a = guardarFornecedor("PT1");
        Fornecedor b = guardarFornecedor("PT2");
        Utilizador conta = guardarUtilizador("forn", Perfil.FORNECEDOR);

        a.atualizarFicha("Novo Nome Lda", "Av. Central 5", "1000-100", "Lisboa");
        a.setIdUtilizador(conta.getId());
        fornecedorDAO.atualizar(a);

        Fornecedor lido = fornecedorDAO.procurarPorId(a.getId()).orElseThrow();
        assertMesmoFornecedor(a, lido);
        assertEquals("Novo Nome Lda", lido.getNome());
        assertEquals("Lisboa", lido.getCidade());
        assertEquals("Fornecedor PT2", fornecedorDAO.procurarPorId(b.getId()).orElseThrow().getNome());
    }

    @Test
    void listarTodosDevolveTodosOsFornecedoresOrdenadosPeloNome() {
        Fornecedor c = fornecedorDAO.inserir(new Fornecedor(0, "Zeta", "PT3", ""));
        Fornecedor a = fornecedorDAO.inserir(new Fornecedor(0, "Alfa", "PT1", ""));
        Fornecedor b = fornecedorDAO.inserir(new Fornecedor(0, "Beta", "PT2", ""));

        List<Fornecedor> lista = fornecedorDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmoFornecedor(a, lista.get(0));
        assertMesmoFornecedor(b, lista.get(1));
        assertMesmoFornecedor(c, lista.get(2));
    }

    @Test
    void listarSemFornecedoresDevolveListaVazia() {
        assertTrue(fornecedorDAO.listarTodos().isEmpty());
    }

    @Test
    void eliminarApagaSoOFornecedorEscolhido() {
        Fornecedor a = guardarFornecedor("PT1");
        Fornecedor b = guardarFornecedor("PT2");

        fornecedorDAO.remover(a.getId());

        assertTrue(fornecedorDAO.procurarPorId(a.getId()).isEmpty());
        assertEquals(1, fornecedorDAO.listarTodos().size());
        assertMesmoFornecedor(b, fornecedorDAO.listarTodos().get(0));
    }

    // ---- erros ----------------------------------------------------------------------------------------

    @Test
    void identificadorRepetidoNaoEGuardadoEDaMensagemClara() {
        guardarFornecedor("PT1");

        DAOException erro = assertThrows(DAOException.class,
                () -> fornecedorDAO.inserir(new Fornecedor(0, "Outro", "PT1", "")));

        assertTrue(erro.getMessage().contains("Já existe um fornecedor com o código 'PT1'"));
        assertEquals(1, fornecedorDAO.listarTodos().size());
    }

    @Test
    void contaJaLigadaAOutroFornecedorNaoEAceite() {
        Utilizador conta = guardarUtilizador("forn", Perfil.FORNECEDOR);
        fornecedorDAO.inserir(new Fornecedor(0, "Alfa", "PT1", "", "", "", "", conta.getId()));
        Fornecedor beta = guardarFornecedor("PT2");

        beta.setIdUtilizador(conta.getId());

        assertThrows(DAOException.class, () -> fornecedorDAO.atualizar(beta));
        assertFalse(fornecedorDAO.procurarPorId(beta.getId()).orElseThrow().temConta());
    }

    @Test
    void atualizarEEliminarUmFornecedorQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> fornecedorDAO.atualizar(new Fornecedor(99, "Ninguém", "PT0", "")));
        assertThrows(DAOException.class, () -> fornecedorDAO.remover(99));
    }

    @Test
    void fornecedorComArtigosNaoSePodeEliminarEFicaIntacto() throws SQLException {
        Fornecedor f = guardarFornecedor("PT1");
        bd.executar("INSERT INTO dbo.Artigo (Nome, Unidade, QuantidadeAtual, IdFornecedor) VALUES ('Toalhas', 'un', 5, "
                + f.getId() + ")");

        DAOException erro = assertThrows(DAOException.class, () -> fornecedorDAO.remover(f.getId()));

        assertTrue(erro.getMessage().contains("artigos ou importações associados"));
        assertMesmoFornecedor(f, fornecedorDAO.procurarPorId(f.getId()).orElseThrow());
    }
}
