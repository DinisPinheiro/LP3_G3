package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;
import com.hotel4you.hotel4you.Utils.LeitorEncomenda;
import com.hotel4you.hotel4you.Utils.LeitorEncomendaJson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testes da S5-02 e S8-04: ficha do fornecedor e atualização a partir dos dados de um XML ou JSON. */
class FornecedorTest {

    private static FornecedorEncomenda doXml(String codigo) {
        return new FornecedorEncomenda(codigo, "ProductHero Lda", "Rua da Alegria", "nº1", "Porto",
                "4000-032", "PT", "Portugal");
    }

    @Test
    void fornecedorSemContaNemMoradaPorOmissao() {
        Fornecedor fornecedor = new Fornecedor(0, "ProductHero", "11PT920", "");
        assertFalse(fornecedor.temConta());
        assertEquals("", fornecedor.getMorada());
        assertEquals("", fornecedor.getCodigoPostal());
        assertEquals("", fornecedor.getCidade());
    }

    @Test
    void atualizarComDadosDoXmlPreencheNomeMoradaPostalECidade() {
        Fornecedor fornecedor = new Fornecedor(1, "Nome antigo", "11PT920", "", "", "", "", 5);
        fornecedor.atualizarDadosDe(doXml("11PT920"));
        assertEquals("ProductHero Lda", fornecedor.getNome());
        assertEquals("Rua da Alegria, nº1", fornecedor.getMorada());
        assertEquals("4000-032", fornecedor.getCodigoPostal());
        assertEquals("Porto", fornecedor.getCidade());
        assertEquals("11PT920", fornecedor.getIdentificador());
        assertTrue(fornecedor.temConta());
    }

    @Test
    void moradaSemSegundaLinhaNaoLevaVirgulaSobrante() {
        assertEquals("Rua da Alegria", Fornecedor.juntarMorada("Rua da Alegria", ""));
        assertEquals("nº1", Fornecedor.juntarMorada("", "nº1"));
        assertEquals("", Fornecedor.juntarMorada(null, null));
    }

    @Test
    void dadosDeOutroFornecedorSaoRecusados() {
        Fornecedor fornecedor = new Fornecedor(1, "ProductHero", "11PT920", "");
        assertThrows(IllegalArgumentException.class, () -> fornecedor.atualizarDadosDe(doXml("22PT111")));
        assertEquals("ProductHero", fornecedor.getNome());
    }

    @Test
    void codigoENomeSaoObrigatorios() {
        assertThrows(IllegalArgumentException.class, () -> new Fornecedor(0, "ProductHero", " ", ""));
        assertThrows(IllegalArgumentException.class, () -> new Fornecedor(0, "", "11PT920", ""));
    }

    private static FornecedorEncomenda doJson() throws IOException {
        byte[] json = Files.readAllBytes(Paths.get("src", "test", "resources", "json", "LIndustrie.json"));
        LeitorEncomenda leitor = new LeitorEncomendaJson();
        assertEquals(FormatoFicheiro.JSON, leitor.formato());
        return leitor.ler(json).fornecedor();
    }

    @Test
    void atualizarComDadosDoJsonPreencheNomeMoradaPostalECidade() throws IOException {
        Fornecedor fornecedor = new Fornecedor(1, "Nome antigo", "964070328", "", "", "", "", 5);
        fornecedor.atualizarDadosDe(doJson());
        assertEquals("L'industrie Alimentaire", fornecedor.getNome());
        assertEquals("Rue internationale de Paris 96", fornecedor.getMorada());
        assertEquals("75001", fornecedor.getCodigoPostal());
        assertEquals("Paris", fornecedor.getCidade());
        assertEquals("964070328", fornecedor.getIdentificador());
    }

    @Test
    void alteracoesListamSoOsCamposQueMudam() {
        Fornecedor fornecedor = new Fornecedor(1, "ProductHero Lda", "11PT920", "",
                "Rua Velha", "4000-032", "Porto", 5);
        List<AlteracaoFicha> alteracoes = fornecedor.alteracoesCom(doXml("11PT920"));
        assertEquals(1, alteracoes.size());
        assertEquals(new AlteracaoFicha("Morada", "Rua Velha", "Rua da Alegria, nº1"), alteracoes.get(0));
    }

    @Test
    void alteracoesDeUmaFichaVaziaListamTodosOsCampos() {
        Fornecedor fornecedor = new Fornecedor(1, "Nome antigo", "11PT920", "", "", "", "", 5);
        List<AlteracaoFicha> alteracoes = fornecedor.alteracoesCom(doXml("11PT920"));
        assertEquals(List.of("Nome", "Morada", "Código postal", "Cidade"),
                alteracoes.stream().map(AlteracaoFicha::campo).toList());
        assertEquals("", alteracoes.get(1).antes());
        assertEquals("Rua da Alegria, nº1", alteracoes.get(1).depois());
    }

    @Test
    void semAlteracoesQuandoAFichaJaTemOsDadosDoFicheiro() {
        Fornecedor fornecedor = new Fornecedor(1, "ProductHero Lda", "11PT920", "",
                "Rua da Alegria, nº1", "4000-032", "Porto", 5);
        assertTrue(fornecedor.alteracoesCom(doXml("11PT920")).isEmpty());
    }

    @Test
    void alteracoesDoJsonComparamComAFichaSemAFalterar() throws IOException {
        Fornecedor fornecedor = new Fornecedor(1, "L'industrie Alimentaire", "964070328", "",
                "Rue de Rivoli 1", "75001", "Paris", 5);
        List<AlteracaoFicha> alteracoes = fornecedor.alteracoesCom(doJson());
        assertEquals(1, alteracoes.size());
        assertEquals("Morada", alteracoes.get(0).campo());
        assertEquals("Rue internationale de Paris 96", alteracoes.get(0).depois());
        assertEquals("Rue de Rivoli 1", fornecedor.getMorada(), "só compara, não altera a ficha");
    }

    @Test
    void nomeVazioNoFicheiroNaoAtualizaAFicha() {
        Fornecedor fornecedor = new Fornecedor(1, "ProductHero", "11PT920", "", "Rua", "1000-001", "Lisboa", 5);
        FornecedorEncomenda semNome = new FornecedorEncomenda("11PT920", " ", "Rua Nova", "", "Porto",
                "4000-032", "PT", "Portugal");
        assertThrows(IllegalArgumentException.class, () -> fornecedor.atualizarDadosDe(semNome));
        assertEquals("ProductHero", fornecedor.getNome());
        assertEquals("Rua", fornecedor.getMorada());
    }

    @Test
    void atualizarFichaNaoAceitaNomeVazio() {
        Fornecedor fornecedor = new Fornecedor(1, "ProductHero", "11PT920", "");
        assertThrows(IllegalArgumentException.class, () -> fornecedor.atualizarFicha(" ", "Rua", "1000-001", "Lisboa"));
        assertEquals("ProductHero", fornecedor.getNome());
    }
}
