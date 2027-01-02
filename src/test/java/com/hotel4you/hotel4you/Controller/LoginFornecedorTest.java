package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.FornecedorDAOMemoria;
import com.hotel4you.hotel4you.DAO.UtilizadorDAOMemoria;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** S10-04: login pelo código do fornecedor, alteração e reposição da palavra-passe. */
class LoginFornecedorTest {

    private UtilizadorDAOMemoria utilizadores;
    private Sessao sessao;
    private LoginController login;
    private GestaoFornecedoresController gestao;
    private Fornecedor fornecedor;
    private Utilizador gestor;

    @BeforeEach
    void preparar() {
        utilizadores = new UtilizadorDAOMemoria();
        FornecedorDAOMemoria fornecedores = new FornecedorDAOMemoria();
        utilizadores.ligarFornecedores(fornecedores);
        sessao = new Sessao();
        login = new LoginController(utilizadores, sessao);
        gestao = new GestaoFornecedoresController(fornecedores, utilizadores, sessao);
        gestor = utilizadores.inserir(Utilizador.novo("gestor", "segredo", "Gestor", Perfil.GESTOR));
        sessao.iniciar(gestor);
        fornecedor = gestao.criarFornecedor("11PT920", "ProductHero", "", "", "", "producthero", "antiga");
        sessao.terminar();
    }

    @Test
    void entraComOCodigoSemDistinguirMaiusculas() {
        assertTrue(login.autenticar("11pt920", "antiga"));
        assertEquals("producthero", sessao.getUtilizadorAtual().orElseThrow().getUsername());
    }

    @Test
    void continuaAEntrarComONomeDeUtilizador() {
        assertTrue(login.autenticar("ProductHero", "antiga"));
    }

    @Test
    void recusaPalavraPasseErradaEContaInativa() {
        assertFalse(login.autenticar("11PT920", "errada"));
        utilizadores.procurarPorUsername("producthero").orElseThrow().setAtivo(false);
        assertFalse(login.autenticar("11PT920", "antiga"));
    }

    @Test
    void fornecedorAlteraAPalavraPasseEFicaEmHash() {
        assertTrue(login.autenticar("11PT920", "antiga"));
        login.alterarPalavraPasse("antiga", "nova123", "nova123");
        assertNotEquals("nova123", utilizadores.procurarPorUsername("producthero").orElseThrow().getPasswordHash());
        assertFalse(login.autenticar("11PT920", "antiga"));
        assertTrue(login.autenticar("11PT920", "nova123"));
    }

    @Test
    void alteracaoInvalidaERecusada() {
        assertTrue(login.autenticar("11PT920", "antiga"));
        assertThrows(IllegalArgumentException.class, () -> login.alterarPalavraPasse("errada", "n", "n"));
        assertThrows(IllegalArgumentException.class, () -> login.alterarPalavraPasse("antiga", "n", "m"));
        assertThrows(IllegalArgumentException.class, () -> login.alterarPalavraPasse("antiga", " ", " "));
        assertTrue(login.autenticar("11PT920", "antiga"));
    }

    @Test
    void gestorRepoeAPalavraPasse() {
        sessao.iniciar(gestor);
        gestao.reporPalavraPasse(fornecedor, "reposta");
        assertTrue(login.autenticar("11PT920", "reposta"));
    }

    @Test
    void soOGestorRepoe() {
        assertTrue(login.autenticar("11PT920", "antiga"));
        assertThrows(SecurityException.class, () -> gestao.reporPalavraPasse(fornecedor, "outra"));
    }
}
