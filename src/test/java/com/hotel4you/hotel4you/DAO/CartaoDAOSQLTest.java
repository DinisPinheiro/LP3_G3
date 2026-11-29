package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link CartaoMagnetico} (S7-04): inserir, obter, atualizar, listar e eliminar no
 * {@link CartaoDAOSQL}, para cartões de cliente, mestre e de funcionário.
 */
class CartaoDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoCartao(CartaoMagnetico esperado, CartaoMagnetico obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getNumero(), obtido.getNumero());
        assertEquals(esperado.isMestre(), obtido.isMestre());
        assertEquals(esperado.isAtivo(), obtido.isAtivo());
        assertEquals(esperado.getIdUtilizador(), obtido.getIdUtilizador());
    }

    @Test
    void inserirGuardaOCartaoEAtribuiOIdGeradoPelaBaseDeDados() {
        CartaoMagnetico cliente = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        CartaoMagnetico mestre = cartaoDAO.inserir(new CartaoMagnetico(1, true));

        assertTrue(cliente.getId() > 0);
        assertTrue(mestre.getId() > cliente.getId());
        assertMesmoCartao(cliente, cartaoDAO.procurarPorId(cliente.getId()).orElseThrow());
        assertMesmoCartao(mestre, cartaoDAO.procurarPorId(mestre.getId()).orElseThrow());
        assertTrue(cartaoDAO.procurarPorId(mestre.getId()).orElseThrow().isMestre());
    }

    @Test
    void cartaoDeFuncionarioGuardaODono() {
        Utilizador rececionista = guardarUtilizador("rececao", Perfil.RECECIONISTA);
        CartaoMagnetico cartao = cartaoDAO.inserir(CartaoMagnetico.paraFuncionario(20, rececionista.getId()));

        CartaoMagnetico lido = cartaoDAO.procurarPorId(cartao.getId()).orElseThrow();

        assertTrue(lido.isDeFuncionario());
        assertEquals(rececionista.getId(), lido.getIdUtilizador());
        assertMesmoCartao(cartao, lido);
    }

    @Test
    void cartaoDeClienteNaoTemDono() {
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(1001, false));

        assertNull(cartaoDAO.procurarPorId(cartao.getId()).orElseThrow().getIdUtilizador());
    }

    @Test
    void obterPorIdEPorNumeroDevolvemOMesmoCartao() {
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(1005, false));

        assertMesmoCartao(cartao, cartaoDAO.procurarPorId(cartao.getId()).orElseThrow());
        assertMesmoCartao(cartao, cartaoDAO.procurarPorNumero(1005).orElseThrow());
    }

    @Test
    void obterCartaoQueNaoExisteDevolveVazio() {
        cartaoDAO.inserir(new CartaoMagnetico(1001, false));

        assertTrue(cartaoDAO.procurarPorId(999).isEmpty());
        assertTrue(cartaoDAO.procurarPorNumero(5555).isEmpty());
    }

    @Test
    void atualizarGuardaOEstadoAtivoSemMudarOsOutrosCartoes() {
        CartaoMagnetico a = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        CartaoMagnetico b = cartaoDAO.inserir(new CartaoMagnetico(1002, false));

        a.desativar();
        cartaoDAO.atualizar(a);

        assertFalse(cartaoDAO.procurarPorId(a.getId()).orElseThrow().isAtivo());
        assertTrue(cartaoDAO.procurarPorId(b.getId()).orElseThrow().isAtivo());
        assertMesmoCartao(a, cartaoDAO.procurarPorId(a.getId()).orElseThrow());
    }

    @Test
    void listarTodosDevolveTodosOsCartoesOrdenadosPeloNumero() {
        CartaoMagnetico c = cartaoDAO.inserir(new CartaoMagnetico(1003, false));
        CartaoMagnetico a = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        CartaoMagnetico b = cartaoDAO.inserir(new CartaoMagnetico(1002, true));

        List<CartaoMagnetico> lista = cartaoDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmoCartao(a, lista.get(0));
        assertMesmoCartao(b, lista.get(1));
        assertMesmoCartao(c, lista.get(2));
    }

    @Test
    void listarSemCartoesDevolveListaVazia() {
        assertTrue(cartaoDAO.listarTodos().isEmpty());
    }

    @Test
    void eliminarApagaSoOCartaoEscolhido() {
        CartaoMagnetico a = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        CartaoMagnetico b = cartaoDAO.inserir(new CartaoMagnetico(1002, false));

        cartaoDAO.remover(a.getId());

        assertTrue(cartaoDAO.procurarPorId(a.getId()).isEmpty());
        assertEquals(1, cartaoDAO.listarTodos().size());
        assertMesmoCartao(b, cartaoDAO.listarTodos().get(0));
    }

    @Test
    void proximoNumeroComecaEm1001EContinuaDepoisDoMaior() {
        assertEquals(CartaoDAO.PRIMEIRO_NUMERO_CLIENTE, cartaoDAO.proximoNumero());

        cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        cartaoDAO.inserir(new CartaoMagnetico(1007, false));

        assertEquals(1008, cartaoDAO.proximoNumero());
    }

    // ---- erros ----------------------------------------------------------------------------------------

    @Test
    void numeroRepetidoNaoEGuardadoEDaMensagemClara() {
        cartaoDAO.inserir(new CartaoMagnetico(1001, false));

        DAOException erro = assertThrows(DAOException.class,
                () -> cartaoDAO.inserir(new CartaoMagnetico(1001, true)));

        assertTrue(erro.getMessage().contains("Já existe um cartão com o número 1001"));
        assertEquals(1, cartaoDAO.listarTodos().size());
    }

    @Test
    void atualizarParaONumeroDeOutroCartaoFalha() {
        cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        CartaoMagnetico b = cartaoDAO.inserir(new CartaoMagnetico(1002, false));

        CartaoMagnetico alterado = new CartaoMagnetico(b.getId(), 1001, false, true);

        assertThrows(DAOException.class, () -> cartaoDAO.atualizar(alterado));
        assertEquals(1002, cartaoDAO.procurarPorId(b.getId()).orElseThrow().getNumero());
    }

    @Test
    void atualizarEEliminarUmCartaoQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> cartaoDAO.atualizar(new CartaoMagnetico(99, 1500, false, true)));
        assertThrows(DAOException.class, () -> cartaoDAO.remover(99));
    }

    @Test
    void cartaoUsadoNumaReservaNaoSePodeEliminarEFicaIntacto() {
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        Cliente cliente = guardarCliente("Maria Silva", "PT1");
        Quarto quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        LocalDate entrada = LocalDate.now().plusDays(1);
        Reserva reserva = reservaDAO.inserir(new Reserva(0, cliente, quarto, entrada, entrada.plusDays(2)));
        reserva.fazerCheckIn(cartao);
        reservaDAO.atualizar(reserva);

        DAOException erro = assertThrows(DAOException.class, () -> cartaoDAO.remover(cartao.getId()));

        assertTrue(erro.getMessage().contains("reservas ou registos de acesso"));
        assertMesmoCartao(cartao, cartaoDAO.procurarPorId(cartao.getId()).orElseThrow());
    }
}
