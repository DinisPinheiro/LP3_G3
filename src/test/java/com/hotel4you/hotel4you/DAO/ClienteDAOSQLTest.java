package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Persistência de {@link Cliente} (S7-04): inserir, obter, atualizar, listar e eliminar no
 * {@link ClienteDAOSQL}, comparando o objeto guardado com o objeto lido da base de dados de teste.
 */
class ClienteDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoCliente(Cliente esperado, Cliente obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getNome(), obtido.getNome());
        assertEquals(esperado.getDocumento(), obtido.getDocumento());
        assertEquals(esperado.getContacto(), obtido.getContacto());
    }

    @Test
    void inserirGuardaOClienteEAtribuiOIdGeradoPelaBaseDeDados() {
        Cliente maria = clienteDAO.inserir(new Cliente(0, "Maria Silva", "PT123456", "910000000"));
        Cliente rui = clienteDAO.inserir(new Cliente(0, "Rui Costa", "PT654321", "920000000"));

        assertTrue(maria.getId() > 0);
        assertTrue(rui.getId() > maria.getId());
        assertMesmoCliente(maria, clienteDAO.procurarPorId(maria.getId()).orElseThrow());
        assertMesmoCliente(rui, clienteDAO.procurarPorId(rui.getId()).orElseThrow());
    }

    @Test
    void obterPorIdEPorDocumentoDevolvemOMesmoCliente() {
        Cliente maria = guardarCliente("Maria Silva", "PT123456");

        assertMesmoCliente(maria, clienteDAO.procurarPorId(maria.getId()).orElseThrow());
        assertMesmoCliente(maria, clienteDAO.procurarPorDocumento("PT123456").orElseThrow());
        assertMesmoCliente(maria, clienteDAO.procurarPorDocumento("  PT123456 ").orElseThrow());
    }

    @Test
    void obterClienteQueNaoExisteDevolveVazio() {
        guardarCliente("Maria Silva", "PT123456");

        assertTrue(clienteDAO.procurarPorId(999).isEmpty());
        assertTrue(clienteDAO.procurarPorDocumento("XX000").isEmpty());
        assertTrue(clienteDAO.procurarPorDocumento(null).isEmpty());
    }

    @Test
    void atualizarGuardaOsNovosDadosSemMudarOsOutrosClientes() {
        Cliente maria = guardarCliente("Maria Silva", "PT123456");
        Cliente rui = guardarCliente("Rui Costa", "PT654321");

        maria.setNome("Maria Silva Santos");
        maria.setDocumento("PT999999");
        maria.setContacto("maria@exemplo.pt");
        clienteDAO.atualizar(maria);

        assertMesmoCliente(maria, clienteDAO.procurarPorId(maria.getId()).orElseThrow());
        assertEquals("Rui Costa", clienteDAO.procurarPorId(rui.getId()).orElseThrow().getNome());
        assertTrue(clienteDAO.procurarPorDocumento("PT123456").isEmpty());
    }

    @Test
    void listarTodosDevolveTodosOsClientesOrdenadosPeloNome() {
        Cliente carlos = guardarCliente("Carlos Dias", "PT3");
        Cliente ana = guardarCliente("Ana Lopes", "PT1");
        Cliente bruno = guardarCliente("Bruno Reis", "PT2");

        List<Cliente> lista = clienteDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmoCliente(ana, lista.get(0));
        assertMesmoCliente(bruno, lista.get(1));
        assertMesmoCliente(carlos, lista.get(2));
    }

    @Test
    void listarSemClientesDevolveListaVazia() {
        assertTrue(clienteDAO.listarTodos().isEmpty());
        assertEquals(0, clienteDAO.contar(null));
    }

    @Test
    void eliminarApagaSoOClienteEscolhido() {
        Cliente maria = guardarCliente("Maria Silva", "PT123456");
        Cliente rui = guardarCliente("Rui Costa", "PT654321");

        clienteDAO.remover(maria.getId());

        assertTrue(clienteDAO.procurarPorId(maria.getId()).isEmpty());
        assertEquals(1, clienteDAO.listarTodos().size());
        assertMesmoCliente(rui, clienteDAO.listarTodos().get(0));
    }

    @Test
    void paginaEContagemRespeitamAPesquisaPorNomeOuDocumento() {
        guardarCliente("Ana Silva", "PT100");
        guardarCliente("Bruno Silva", "PT200");
        guardarCliente("Carla Santos", "PT300");

        assertEquals(2, clienteDAO.contar("silva"));
        assertEquals(1, clienteDAO.contar("PT300"));
        assertEquals(3, clienteDAO.contar("  "));

        List<Cliente> primeira = clienteDAO.listarPagina(null, 0, 2);
        List<Cliente> segunda = clienteDAO.listarPagina(null, 1, 2);
        assertEquals(2, primeira.size());
        assertEquals(1, segunda.size());
        assertEquals("Ana Silva", primeira.get(0).getNome());
        assertEquals("Carla Santos", segunda.get(0).getNome());
        assertThrows(IllegalArgumentException.class, () -> clienteDAO.listarPagina(null, -1, 10));
    }

    // ---- erros --------------------------------------------------------------------------------------

    @Test
    void documentoRepetidoNaoEGuardadoEDaMensagemClara() {
        guardarCliente("Maria Silva", "PT123456");

        DAOException erro = assertThrows(DAOException.class,
                () -> clienteDAO.inserir(new Cliente(0, "Outra Pessoa", "PT123456", "")));

        assertTrue(erro.getMessage().contains("Já existe um cliente com o NIF/documento 'PT123456'"));
        assertEquals(1, clienteDAO.listarTodos().size());
    }

    @Test
    void atualizarParaODocumentoDeOutroClienteFalhaENadaMuda() {
        guardarCliente("Maria Silva", "PT123456");
        Cliente rui = guardarCliente("Rui Costa", "PT654321");

        rui.setDocumento("PT123456");
        assertThrows(DAOException.class, () -> clienteDAO.atualizar(rui));

        assertEquals("PT654321", clienteDAO.procurarPorId(rui.getId()).orElseThrow().getDocumento());
    }

    @Test
    void atualizarEEliminarUmClienteQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> clienteDAO.atualizar(new Cliente(99, "Ninguém", "PT0", "")));
        assertThrows(DAOException.class, () -> clienteDAO.remover(99));
    }

    @Test
    void clienteComReservasNaoSePodeEliminarEFicaIntacto() {
        Cliente maria = guardarCliente("Maria Silva", "PT123456");
        LocalDate entrada = LocalDate.now().plusDays(5);
        reservaDAO.inserir(new Reserva(0, maria, guardarQuarto(205, TipoQuarto.DUPLO), entrada, entrada.plusDays(2)));

        DAOException erro = assertThrows(DAOException.class, () -> clienteDAO.remover(maria.getId()));

        assertTrue(erro.getMessage().contains("reservas associadas"));
        assertMesmoCliente(maria, clienteDAO.procurarPorId(maria.getId()).orElseThrow());
    }
}
