package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-05: persistência do campo {@code Consumivel} do produto ({@code dbo.Artigo}), indicado na criação do
 * produto, e ordem da lista de produtos.
 */
class ProdutoConsumivelDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 5, 10, 0, 0);

    private Utilizador gestor;
    private Fornecedor fornecedor;

    @BeforeEach
    void guardarGestorEFornecedor() {
        gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        fornecedor = guardarFornecedor("PT1");
    }

    private MovimentoStock entrada(String nome, boolean consumivel, int quantidade) {
        Artigo pedido = new Artigo(0, nome, "un", 0);
        pedido.setConsumivel(consumivel);
        return new MovimentoStock(TipoMovimento.ENTRADA, quantidade, AGORA, gestor, pedido);
    }

    @Test
    void produtoNovoGuardaAIndicacaoDeConsumivelNaCriacao() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champo", true, 20), entrada("Toalha", false, 10)));

        assertTrue(artigo("Champo").isConsumivel());
        assertFalse(artigo("Toalha").isConsumivel());
    }

    @Test
    void entradaDeProdutoQueJaExisteNaoMudaAIndicacaoDeConsumivel() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champo", true, 20)));

        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champo", false, 5)));

        Artigo champo = artigo("Champo");
        assertTrue(champo.isConsumivel());
        assertEquals(25, champo.getQuantidadeAtual());
    }

    @Test
    void indicacaoDadaNaCriacaoPodeSerTrocadaDepois() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champo", true, 20)));

        stockDAO.definirConsumivel(artigo("Champo").getId(), false);

        assertFalse(artigo("Champo").isConsumivel());
    }

    @Test
    void listaDeProdutosVemOrdenadaPorNome() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalha", false, 1), entrada("Champo", true, 1),
                entrada("Sabonete", true, 1), entrada("Almofada", false, 1)));

        List<String> nomes = stockDAO.listarArtigos().stream().map(Artigo::getNome).toList();

        assertEquals(List.of("Almofada", "Champo", "Sabonete", "Toalha"), nomes);
    }
}
