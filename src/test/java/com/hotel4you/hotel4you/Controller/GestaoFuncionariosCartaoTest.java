package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.Controller.GestaoFuncionariosController.FuncionarioComCartao;
import com.hotel4you.hotel4you.DAO.CartaoDAOMemoria;
import com.hotel4you.hotel4you.DAO.UtilizadorDAOMemoria;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes da emissão do cartão próprio ao criar um funcionário e da lista de funcionários com o
 * número do cartão (S6-06): os gestores partilham os cartões mestre (1 e 2) e os outros funcionários
 * com os números a partir de 201.
 */
class GestaoFuncionariosCartaoTest {

    private UtilizadorDAOMemoria utilizadores;
    private CartaoDAOMemoria cartoes;
    private GestaoFuncionariosController controller;

    @BeforeEach
    void preparar() {
        utilizadores = new UtilizadorDAOMemoria();
        cartoes = new CartaoDAOMemoria();
        Sessao sessao = new Sessao();
        sessao.iniciar(new Utilizador(1, "gestor", "hash", "Gestor", Perfil.GESTOR, true));
        controller = new GestaoFuncionariosController(utilizadores, cartoes, sessao);
    }

    @Test
    void osGestoresSoTemOsCartoesUmEDois() {
        assertEquals(1, controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR));
        assertEquals(1, controller.criarFuncionario("Eva", "eva", "abc123456", Perfil.GESTOR));
        assertEquals(1, controller.criarFuncionario("Zé", "ze", "abc123456", Perfil.GESTOR));

        assertEquals(2, cartoes.listarTodos().size());
        for (FuncionarioComCartao item : controller.listarFuncionariosComCartao()) {
            assertEquals(1, item.cartao().getNumero());
            assertEquals(2, item.segundoCartao().getNumero());
        }
    }

    @Test
    void gestorExistenteTambemPartilhaOsDoisCartoes() {
        utilizadores.inserir(Utilizador.novo("gestor", "abc123456", "Gestor", Perfil.GESTOR));
        controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR);

        for (FuncionarioComCartao item : controller.listarFuncionariosComCartao()) {
            assertEquals(1, item.cartao().getNumero());
            assertEquals(2, item.segundoCartao().getNumero());
        }
    }

    @Test
    void osNumerosDosGestoresNaoSaoOsDosOutrosFuncionarios() {
        controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR);
        controller.criarFuncionario("Eva", "eva", "abc123456", Perfil.GESTOR);
        int rececionista = controller.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA);

        assertEquals(201, rececionista);
        // O 1 e o 2 já são dos gestores: não há mais números para gestores.
        assertEquals(0, cartoes.proximoNumeroMestre());
    }

    @Test
    void gestoresPartilhamOsCartoesMestre() {
        int primeiro = controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR);
        int segundo = controller.criarFuncionario("Eva", "eva", "abc123456", Perfil.GESTOR);

        assertEquals(1, primeiro);
        assertEquals(1, segundo);

        CartaoMagnetico cartao = cartoes.procurarPorNumero(primeiro).orElseThrow();
        assertTrue(cartao.isMestre());
        assertFalse(cartao.isDeFuncionario());
        assertNull(cartao.getIdUtilizador());
    }

    @Test
    void rececionistaRecebeUmCartaoProprioQueNaoEMestre() {
        int numero = controller.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA);

        CartaoMagnetico cartao = cartoes.procurarPorNumero(numero).orElseThrow();
        Utilizador ana = utilizadores.procurarPorUsername("ana").orElseThrow();

        assertEquals(201, numero);
        assertFalse(cartao.isMestre());
        assertTrue(cartao.isDeFuncionario());
        assertEquals(ana.getId(), cartao.getIdUtilizador());
        assertTrue(cartao.isAtivo());
    }

    @Test
    void cozinheiroEFuncionarioTambemRecebemCartaoComNumerosSeguidos() {
        int cozinheiro = controller.criarFuncionario("Cozinha", "coz", "abc123456", Perfil.EMPRESA_RESTAURACAO);
        int funcionario = controller.criarFuncionario("Limpeza", "limp", "abc123456", Perfil.FUNCIONARIO);

        assertEquals(201, cozinheiro);
        assertEquals(202, funcionario);
    }

    @Test
    void numerosDosGestoresEDosFuncionariosNaoSeMisturam() {
        controller.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA);
        int gestor = controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR);

        assertEquals(1, gestor);
    }

    @Test
    void fornecedorNaoRecebeCartao() {
        int numero = controller.criarFuncionario("Forn", "forn", "abc123456", Perfil.FORNECEDOR);

        assertEquals(0, numero);
        assertTrue(cartoes.listarTodos().isEmpty());
    }

    @Test
    void semAcessoAosCartoesNaoEmiteCartao() {
        Sessao sessao = new Sessao();
        sessao.iniciar(new Utilizador(1, "gestor", "hash", "Gestor", Perfil.GESTOR, true));
        GestaoFuncionariosController semCartoes = new GestaoFuncionariosController(new UtilizadorDAOMemoria(), sessao);

        assertEquals(0, semCartoes.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA));
    }

    @Test
    void listaDosFuncionariosMostraOCartaoDeCadaUm() {
        controller.criarFuncionario("Rui", "rui", "abc123456", Perfil.GESTOR);
        controller.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA);
        controller.criarFuncionario("Forn", "forn", "abc123456", Perfil.FORNECEDOR);

        List<FuncionarioComCartao> lista = controller.listarFuncionariosComCartao();

        assertEquals(3, lista.size());
        assertEquals(1, cartaoDe(lista, "rui").getNumero());
        assertTrue(cartaoDe(lista, "rui").isMestre());
        assertEquals(201, cartaoDe(lista, "ana").getNumero());
        assertNull(cartaoDe(lista, "forn"));
    }

    @Test
    void listaSemAcessoAosCartoesNaoTemCartoes() {
        Sessao sessao = new Sessao();
        sessao.iniciar(new Utilizador(1, "gestor", "hash", "Gestor", Perfil.GESTOR, true));
        UtilizadorDAOMemoria outros = new UtilizadorDAOMemoria();
        GestaoFuncionariosController semCartoes = new GestaoFuncionariosController(outros, sessao);
        semCartoes.criarFuncionario("Ana", "ana", "abc123456", Perfil.RECECIONISTA);

        assertNull(cartaoDe(semCartoes.listarFuncionariosComCartao(), "ana"));
    }

    private static CartaoMagnetico cartaoDe(List<FuncionarioComCartao> lista, String username) {
        return lista.stream()
                .filter(item -> item.funcionario().getUsername().equals(username))
                .findFirst()
                .orElseThrow()
                .cartao();
    }
}
