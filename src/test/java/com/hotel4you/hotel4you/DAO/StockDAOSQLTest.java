package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência do stock (S7-04): entradas de artigos de um fornecedor, listagem dos artigos, saídas e
 * histórico de movimentos, no {@link StockDAOSQL}.
 */
class StockDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 22, 9, 30, 0);

    private Utilizador gestor;
    private Fornecedor fornecedor;

    @BeforeEach
    void guardarGestorEFornecedor() {
        gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        fornecedor = guardarFornecedor("PT1");
    }

    private MovimentoStock entrada(String artigo, int quantidade) {
        return new MovimentoStock(TipoMovimento.ENTRADA, quantidade, AGORA, gestor,
                new Artigo(0, artigo, "un", 0));
    }

    @Test
    void entradaCriaOArtigoNoStockLigadoAoFornecedor() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 25)));

        Artigo toalhas = artigo("Toalhas");
        assertTrue(toalhas.getId() > 0);
        assertEquals("un", toalhas.getUnidade());
        assertEquals(25, toalhas.getQuantidadeAtual());
        assertEquals(25, toalhas.getQuantidadeDisponivel());
        assertEquals(fornecedor.getId(), toalhas.getFornecedor().getId());
        assertFalse(toalhas.isConsumivel());
    }

    @Test
    void entradaDeArtigoQueJaExisteSomaAQuantidade() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 25)));
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 10)));

        assertEquals(1, stockDAO.listarArtigos().size());
        assertEquals(35, artigo("Toalhas").getQuantidadeAtual());
    }

    @Test
    void entradaDeVariosArtigosGuardaTodos() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 5), entrada("Champô", 8),
                entrada("Almofadas", 3)));

        List<Artigo> artigos = stockDAO.listarArtigos();

        // Ordenados pelo nome.
        assertEquals(List.of("Almofadas", "Champô", "Toalhas"), artigos.stream().map(Artigo::getNome).toList());
        assertEquals(8, artigo("Champô").getQuantidadeAtual());
    }

    @Test
    void fornecedorNovoEGuardadoNaEntradaEJaNaoEDuplicadoNaSeguinte() {
        Fornecedor novo = new Fornecedor(0, "Têxteis do Sul", "PT777", "289000000");

        stockDAO.registarEntrada(novo, List.of(entrada("Lençóis", 12)));
        stockDAO.registarEntrada(new Fornecedor(0, "Têxteis do Sul", "PT777", ""), List.of(entrada("Lençóis", 3)));

        assertTrue(novo.getId() > 0);
        assertEquals(2, fornecedorDAO.listarTodos().size());
        assertEquals(15, artigo("Lençóis").getQuantidadeAtual());
    }

    @Test
    void listarSemArtigosDevolveListaVazia() {
        assertTrue(stockDAO.listarArtigos().isEmpty());
        assertTrue(stockDAO.listarSaidas().isEmpty());
    }

    @Test
    void saidaDescontaOStockEFicaNoHistoricoComAJustificacao() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Televisão", 4)));
        Artigo tv = artigo("Televisão");

        stockDAO.registarSaidas(List.of(new MovimentoStock(TipoMovimento.SAIDA, 1, AGORA.plusDays(1), gestor, tv,
                "Ecrã partido")));

        assertEquals(3, artigo("Televisão").getQuantidadeAtual());
        List<MovimentoStock> historico = stockDAO.listarSaidas();
        assertEquals(1, historico.size());
        assertEquals(TipoMovimento.SAIDA, historico.get(0).getTipo());
        assertEquals(1, historico.get(0).getQuantidade());
        assertEquals("Ecrã partido", historico.get(0).getJustificacao());
        assertEquals(AGORA.plusDays(1), historico.get(0).getDataHora());
        assertEquals("gestor", historico.get(0).getUtilizador().getUsername());
        assertEquals("Televisão", historico.get(0).getArtigo().getNome());
    }

    @Test
    void historicoDeSaidasVemDasMaisRecentesParaAsMaisAntigas() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 10)));
        Artigo toalhas = artigo("Toalhas");

        stockDAO.registarSaidas(List.of(
                new MovimentoStock(TipoMovimento.SAIDA, 1, AGORA.plusDays(1), gestor, toalhas, "Rasgada"),
                new MovimentoStock(TipoMovimento.SAIDA, 2, AGORA.plusDays(3), gestor, toalhas, "Manchadas"),
                new MovimentoStock(TipoMovimento.SAIDA, 3, AGORA.plusDays(2), gestor, toalhas, "Perdidas")));

        assertEquals(List.of("Manchadas", "Perdidas", "Rasgada"),
                stockDAO.listarSaidas().stream().map(MovimentoStock::getJustificacao).toList());
        assertEquals(4, artigo("Toalhas").getQuantidadeAtual());
    }

    @Test
    void saidaMaiorQueOStockNaoEGuardadaENadaMuda() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 2)));
        Artigo toalhas = artigo("Toalhas");

        assertThrows(DAOException.class, () -> stockDAO.registarSaidas(List.of(
                new MovimentoStock(TipoMovimento.SAIDA, 5, AGORA, gestor, toalhas, "Demais"))));

        assertEquals(2, artigo("Toalhas").getQuantidadeAtual());
        assertTrue(stockDAO.listarSaidas().isEmpty());
    }

    @Test
    void saidaNaoAceitaMovimentosDeEntrada() {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", 2)));
        Artigo toalhas = artigo("Toalhas");

        assertThrows(IllegalArgumentException.class, () -> stockDAO.registarSaidas(
                List.of(new MovimentoStock(TipoMovimento.ENTRADA, 1, AGORA, gestor, toalhas))));
    }

    @Test
    void definirConsumivelFicaGuardado() throws SQLException {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champô", 10)));
        int id = artigo("Champô").getId();

        stockDAO.definirConsumivel(id, true);
        assertTrue(artigo("Champô").isConsumivel());

        stockDAO.definirConsumivel(id, false);
        assertFalse(artigo("Champô").isConsumivel());
    }

    @Test
    void definirConsumivelDeArtigoQueNaoExisteFalha() {
        assertThrows(DAOException.class, () -> stockDAO.definirConsumivel(999, true));
    }
}
