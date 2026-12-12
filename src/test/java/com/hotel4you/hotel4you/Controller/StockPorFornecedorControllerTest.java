package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.StockDAOMemoria;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.ProdutoCoincidente;
import com.hotel4you.hotel4you.Model.StockFornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Utils.RecursosDeTeste;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S9-06 (dois fornecedores enviam o mesmo artigo) e S9-08 (histórico de movimentos por produto) no controller.
 */
class StockPorFornecedorControllerTest {

    private StockDAOMemoria dao;
    private Sessao sessao;
    private GestaoStockController controller;
    private EncomendaFornecedor deA;
    private EncomendaFornecedor deB;
    private String produto;

    @BeforeEach
    void preparar() throws Exception {
        dao = new StockDAOMemoria();
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        controller = new GestaoStockController(dao, sessao);
        deA = RecursosDeTeste.ler(Paths.get("src", "test", "resources", "xml", "ProductHero.xml"));
        deB = new EncomendaFornecedor("OC-B1", deA.data(),
                new FornecedorEncomenda("22PT555", "Outro Fornecedor", "Rua", "1", "Porto", "4000-032", "PT", "Portugal"),
                deA.linhas());
        produto = deA.linhas().get(0).descricao().trim();
    }

    private Artigo artigo(String nome) {
        return dao.listarArtigos().stream().filter(a -> a.getNome().equals(nome)).findFirst().orElseThrow();
    }

    private int quantidadeDe(Artigo artigo, String nomeFornecedor) {
        return artigo.getStockPorFornecedor().stream()
                .filter(s -> s.fornecedor().getNome().equals(nomeFornecedor))
                .mapToInt(StockFornecedor::quantidade).sum();
    }

    @Test
    void mesmoProdutoDeDoisFornecedoresMantemOProdutoEMostraACadaQuantidade() {
        controller.darEntrada(deA);
        int quantidadeA = artigo(produto).getQuantidadeAtual();

        controller.darEntrada(deB, Map.of(), Map.of(), Map.of(produto, true));

        Artigo mestre = artigo(produto);
        assertEquals(deA.linhas().size(), dao.listarArtigos().size(), "nenhum produto foi apagado nem duplicado");
        assertEquals(2 * quantidadeA, mestre.getQuantidadeAtual());
        assertEquals(quantidadeA, quantidadeDe(mestre, "ProductHero"));
        assertEquals(quantidadeA, quantidadeDe(mestre, "Outro Fornecedor"));
    }

    @Test
    void semDecisaoOProdutoCoincidenteEOMesmo() {
        controller.darEntrada(deA);
        controller.darEntrada(deB);

        assertEquals(deA.linhas().size(), dao.listarArtigos().size());
        assertEquals(2, artigo(produto).getStockPorFornecedor().size());
    }

    @Test
    void produtosCoincidentesSaoOsQueJaExistemSoDeOutrosFornecedores() {
        assertTrue(controller.consultarProdutosCoincidentes(deA).isEmpty(), "ainda não há stock");
        controller.darEntrada(deA);

        assertTrue(controller.consultarProdutosCoincidentes(deA).isEmpty(), "é o mesmo fornecedor");
        List<ProdutoCoincidente> coincidentes = controller.consultarProdutosCoincidentes(deB);
        assertEquals(deA.linhas().size(), coincidentes.size());
        assertEquals(produto, coincidentes.get(0).descricao());
        assertEquals(List.of("ProductHero"), coincidentes.get(0).fornecedoresExistentes());
    }

    @Test
    void decidirQueEDiferenteCriaUmProdutoAParteSemMexerNoExistente() {
        controller.darEntrada(deA);
        int quantidadeA = artigo(produto).getQuantidadeAtual();

        controller.darEntrada(deB, Map.of(), Map.of(), Map.of(produto, false));

        String separado = produto + " (Outro Fornecedor)";
        assertEquals(quantidadeA, artigo(produto).getQuantidadeAtual(), "o produto existente não mudou");
        assertEquals(1, artigo(produto).getStockPorFornecedor().size());
        assertEquals(quantidadeA, artigo(separado).getQuantidadeAtual());
        assertEquals(deA.linhas().size() + 1, dao.listarArtigos().size());
    }

    @Test
    void produtoDecididoDiferenteContaComoNovoParaOConsumivel() {
        controller.darEntrada(deA);

        assertTrue(controller.consultarProdutosNovos(deB).isEmpty());
        assertEquals(List.of(produto), controller.consultarProdutosNovos(deB, Map.of(produto, false)));
    }

    @Test
    void saidaDescontaAoFornecedorMaisAntigo() {
        controller.darEntrada(deA);
        controller.darEntrada(deB);
        Artigo mestre = artigo(produto);
        int cadaUm = mestre.getQuantidadeAtual() / 2;

        controller.darSaida(mestre.getId(), cadaUm + 1, "Perdido");

        Artigo depois = artigo(produto);
        assertEquals(0, quantidadeDe(depois, "ProductHero"));
        assertEquals(cadaUm - 1, quantidadeDe(depois, "Outro Fornecedor"));
    }

    // ---- S9-08 ------------------------------------------------------------------------------------------

    @Test
    void movimentosSaoSoDoProdutoEscolhido() {
        controller.darEntrada(deA);
        Artigo escolhido = artigo(produto);
        controller.darSaida(escolhido.getId(), 1, "Partido");

        List<MovimentoStock> movimentos = controller.consultarMovimentos(escolhido.getId());

        assertEquals(2, movimentos.size());
        assertTrue(movimentos.stream().allMatch(m -> m.getArtigo().getId() == escolhido.getId()));
        assertEquals(TipoMovimento.SAIDA, movimentos.get(0).getTipo());
        assertEquals(TipoMovimento.ENTRADA, movimentos.get(1).getTipo());
    }

    @Test
    void semProdutoSelecionadoAListaEstaSempreVazia() {
        controller.darEntrada(deA);

        assertTrue(controller.consultarMovimentos(null).isEmpty());
    }

    @Test
    void produtoQueNaoExisteEUmErro() {
        assertThrows(IllegalArgumentException.class, () -> controller.consultarMovimentos(9999));
    }

    @Test
    void soORececionistaOuOGestorVeemOHistorico() {
        sessao.iniciar(Utilizador.novo("forn", "forn12345", "Fornecedor", Perfil.FORNECEDOR));

        assertThrows(SecurityException.class, () -> controller.consultarMovimentos(1));
    }
}
