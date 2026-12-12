package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.Utils.PastaImportacoes;
import com.hotel4you.hotel4you.DAO.FornecedorDAOMemoria;
import com.hotel4you.hotel4you.DAO.ImportacaoDAOMemoria;
import com.hotel4you.hotel4you.DAO.StockDAOMemoria;
import com.hotel4you.hotel4you.DAO.UtilizadorDAOMemoria;
import com.hotel4you.hotel4you.DAO.XsdDAOMemoria;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.RecursosDeTeste;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-05: na criação do produto indica-se se é consumível. Os produtos nascem quando um ficheiro do fornecedor
 * dá entrada em stock; quem aprova indica, para cada produto novo, se é consumível. Um produto que já existe
 * mantém a indicação que tem.
 */
class ConsumivelNaCriacaoDoProdutoTest {

    @TempDir
    Path pasta;

    private StockDAOMemoria stock;
    private Sessao sessao;
    private GestaoStockController controller;
    private EncomendaFornecedor encomenda;
    private List<String> produtos;

    @BeforeEach
    void preparar() throws Exception {
        stock = new StockDAOMemoria();
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        controller = new GestaoStockController(stock, sessao);
        encomenda = RecursosDeTeste.ler(Paths.get("src", "test", "resources", "xml", "ProductHero.xml"));
        produtos = encomenda.linhas().stream().map(linha -> linha.descricao().trim()).toList();
    }

    private Artigo artigo(String nome) {
        return stock.listarArtigos().stream().filter(a -> a.getNome().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void produtosNovosSaoOsQueAindaNaoExistemEmStockPelaOrdemDoFicheiro() {
        assertEquals(produtos, controller.consultarProdutosNovos(encomenda));

        controller.darEntrada(encomenda);

        assertTrue(controller.consultarProdutosNovos(encomenda).isEmpty(), "já existem todos");
    }

    @Test
    void produtoNovoFicaConsumivelOuNaoConformeIndicadoNaCriacao() {
        String consumivel = produtos.get(0);
        String duravel = produtos.get(1);

        controller.darEntrada(encomenda, Map.of(), Map.of(consumivel, true, duravel, false));

        assertTrue(artigo(consumivel).isConsumivel());
        assertFalse(artigo(duravel).isConsumivel());
    }

    @Test
    void produtoNovoSemIndicacaoFicaNaoConsumivel() {
        controller.darEntrada(encomenda);

        assertTrue(controller.consultarStock().stream().noneMatch(Artigo::isConsumivel));
    }

    @Test
    void aIndicacaoNaoDistingueMaiusculasDeMinusculas() {
        controller.darEntrada(encomenda, Map.of(), Map.of(produtos.get(0).toUpperCase(), true));

        assertTrue(artigo(produtos.get(0)).isConsumivel());
    }

    @Test
    void produtoQueJaExisteMantemAIndicacaoQueTem() {
        controller.darEntrada(encomenda, Map.of(), Map.of(produtos.get(0), true));

        controller.darEntrada(encomenda, Map.of(), Map.of(produtos.get(0), false, produtos.get(1), true));

        assertTrue(artigo(produtos.get(0)).isConsumivel(), "a segunda entrada não muda um produto que já existia");
        assertFalse(artigo(produtos.get(1)).isConsumivel());
    }

    @Test
    void soORececionistaOuOGestorConsultamOsProdutosNovos() {
        Utilizador fornecedor = Utilizador.novo("forn", "forn12345", "Fornecedor", Perfil.FORNECEDOR);
        sessao.iniciar(fornecedor);

        assertThrows(SecurityException.class, () -> controller.consultarProdutosNovos(encomenda));
    }

    // ---- na aprovação do ficheiro do fornecedor ----------------------------------------------------------

    @Test
    void aprovarComIndicacoesCriaOsProdutosNovosComOConsumivelEscolhido() throws Exception {
        UtilizadorDAOMemoria utilizadores = new UtilizadorDAOMemoria();
        FornecedorDAOMemoria fornecedores = new FornecedorDAOMemoria();
        ImportacaoDAOMemoria importacoes = new ImportacaoDAOMemoria();
        GestaoXsdController xsd = new GestaoXsdController(new XsdDAOMemoria(), sessao);
        ImportacaoFornecedorController envio = new ImportacaoFornecedorController(importacoes, fornecedores, xsd, sessao, new PastaImportacoes(pasta.resolve("importacoes")));
        AprovacaoImportacoesController aprovacao =
                new AprovacaoImportacoesController(importacoes, controller, xsd, sessao, new PastaImportacoes(pasta.resolve("importacoes")));
        Utilizador conta = utilizadores.inserir(Utilizador.novo("producthero", "segredo", "ProductHero",
                Perfil.FORNECEDOR));
        fornecedores.inserir(new Fornecedor(0, "ProductHero", "11PT920", "", "", "", "", conta.getId()));
        sessao.iniciar(conta);
        envio.importarXsd(RecursosDeTeste.xsd());
        Path ficheiro = Files.writeString(pasta.resolve("entrega.xml"),
                Files.readString(Paths.get("src", "test", "resources", "xml", "ProductHero.xml"),
                        StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        int id = envio.enviar(ficheiro, false).getId();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Rececionista", Perfil.RECECIONISTA));

        List<String> novos = aprovacao.consultarProdutosNovos(id);
        assertEquals(produtos, novos);
        aprovacao.aprovar(id, Map.of(), Map.of(novos.get(2), true));

        assertTrue(artigo(novos.get(2)).isConsumivel());
        assertEquals(1, stock.listarArtigos().stream().filter(Artigo::isConsumivel).count());
        assertTrue(aprovacao.consultarProdutosNovos(id).isEmpty(), "depois de aprovado já existem em stock");
    }
}
