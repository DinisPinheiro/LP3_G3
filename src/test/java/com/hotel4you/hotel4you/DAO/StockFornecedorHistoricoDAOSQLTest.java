package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.StockFornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S9-06 (stock por fornecedor) e S9-08 (histórico de movimentos por produto) no {@link StockDAOSQL}.
 */
class StockFornecedorHistoricoDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime ANTES = LocalDateTime.of(2026, 12, 1, 9, 0, 0);
    private static final LocalDateTime DEPOIS = LocalDateTime.of(2026, 12, 5, 9, 0, 0);

    private Utilizador gestor;
    private Fornecedor fornecedorA;
    private Fornecedor fornecedorB;

    @BeforeEach
    void preparar() {
        gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        fornecedorA = guardarFornecedor("PT1");
        fornecedorB = guardarFornecedor("PT2");
    }

    private MovimentoStock entrada(String artigo, int quantidade, LocalDateTime quando) {
        return new MovimentoStock(TipoMovimento.ENTRADA, quantidade, quando, gestor, new Artigo(0, artigo, "un", 0));
    }

    private Fornecedor copia(Fornecedor original) {
        return new Fornecedor(0, original.getNome(), original.getIdentificador(), original.getContacto());
    }

    private int quantidadeDe(Artigo artigo, String identificador) {
        return artigo.getStockPorFornecedor().stream()
                .filter(s -> s.fornecedor().getIdentificador().equals(identificador))
                .mapToInt(StockFornecedor::quantidade).sum();
    }

    // ---- S9-06 ------------------------------------------------------------------------------------------

    @Test
    void doisFornecedoresDoMesmoArtigoNaoSeSubstituemEOStockMostraCadaQuantidade() {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 30, ANTES)));
        stockDAO.registarEntrada(copia(fornecedorB), List.of(entrada("Champô", 20, DEPOIS)));

        List<Artigo> artigos = stockDAO.listarArtigos();
        assertEquals(1, artigos.size(), "o produto mestre mantém-se: não há produto duplicado");
        Artigo champo = artigos.get(0);
        assertEquals(50, champo.getQuantidadeAtual());
        assertEquals(2, champo.getStockPorFornecedor().size());
        assertEquals(30, quantidadeDe(champo, "PT1"));
        assertEquals(20, quantidadeDe(champo, "PT2"));
        assertEquals("Fornecedor PT1: 30 un; Fornecedor PT2: 20 un", champo.descreverStockPorFornecedor());
    }

    @Test
    void omesmoFornecedorSomaNaSuaLinha() {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 30, ANTES)));
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 5, DEPOIS)));

        Artigo champo = artigo("Champô");
        assertEquals(1, champo.getStockPorFornecedor().size());
        assertEquals(35, quantidadeDe(champo, "PT1"));
        assertEquals(35, champo.getQuantidadeAtual());
    }

    @Test
    void saidaDescontaPrimeiroAoFornecedorComAEntradaMaisAntiga() {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 30, ANTES)));
        stockDAO.registarEntrada(copia(fornecedorB), List.of(entrada("Champô", 20, DEPOIS)));
        Artigo champo = artigo("Champô");

        stockDAO.registarSaidas(List.of(new MovimentoStock(TipoMovimento.SAIDA, 35, DEPOIS.plusDays(1), gestor,
                champo, "Perdido")));

        Artigo depois = artigo("Champô");
        assertEquals(15, depois.getQuantidadeAtual());
        assertEquals(0, quantidadeDe(depois, "PT1"));
        assertEquals(15, quantidadeDe(depois, "PT2"));
    }

    @Test
    void converterCaixasMultiplicaAQuantidadeDeCadaFornecedor() throws SQLException {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Toalhas", 3, ANTES)));
        stockDAO.registarEntrada(copia(fornecedorB), List.of(entrada("Toalhas", 2, DEPOIS)));
        bd.executar("UPDATE dbo.Artigo SET Unidade = 'cx' WHERE Nome = 'Toalhas'");

        stockDAO.guardarConversaoCaixa(artigo("Toalhas").getId(), 10, true);

        Artigo toalhas = artigo("Toalhas");
        assertEquals(50, toalhas.getQuantidadeAtual());
        assertEquals(30, quantidadeDe(toalhas, "PT1"));
        assertEquals(20, quantidadeDe(toalhas, "PT2"));
    }

    // ---- S9-08 ------------------------------------------------------------------------------------------

    @Test
    void historicoTemSoOsMovimentosDoProdutoDoMaisRecenteParaOMaisAntigo() {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 30, ANTES), entrada("Toalhas", 10, ANTES)));
        Artigo champo = artigo("Champô");
        stockDAO.registarSaidas(List.of(new MovimentoStock(TipoMovimento.SAIDA, 4, DEPOIS, gestor, champo, "Partido")));

        List<MovimentoStock> historico = stockDAO.listarMovimentos(champo.getId());

        assertEquals(2, historico.size(), "só os movimentos do champô");
        assertEquals(TipoMovimento.SAIDA, historico.get(0).getTipo());
        assertEquals(4, historico.get(0).getQuantidade());
        assertEquals(DEPOIS, historico.get(0).getDataHora());
        assertEquals(TipoMovimento.ENTRADA, historico.get(1).getTipo());
        assertTrue(historico.get(1).getJustificacao().contains("Fornecedor PT1"));
        assertNull(historico.get(1).getIdReserva());
        assertEquals("-", historico.get(1).descreverReservaQuarto());
        assertTrue(stockDAO.listarMovimentos(99999).isEmpty());
    }

    @Test
    void consumoEDevolucaoFicamLigadosAReservaEAoQuarto() throws SQLException {
        stockDAO.registarEntrada(copia(fornecedorA), List.of(entrada("Champô", 20, ANTES), entrada("Toalhas", 10, ANTES)));
        Cliente cliente = guardarCliente("Ana", "PT500");
        Quarto quarto = guardarQuarto(205, TipoQuarto.DUPLO);
        Reserva reserva = reservaDAO.inserir(new Reserva(0, cliente, quarto, LocalDate.of(2026, 12, 6),
                LocalDate.of(2026, 12, 8)));
        Artigo champo = artigo("Champô");
        Artigo toalhas = artigo("Toalhas");

        stockDAO.registarSaidas(List.of(
                new MovimentoStock(TipoMovimento.UTILIZACAO, 3, DEPOIS, gestor, champo, "Consumo",
                        reserva.getId(), quarto.getNumero()),
                new MovimentoStock(TipoMovimento.DEVOLUCAO, 2, DEPOIS, gestor, toalhas, "Devolvido",
                        reserva.getId(), quarto.getNumero())));

        assertEquals(17, artigo("Champô").getQuantidadeAtual());
        assertEquals(10, artigo("Toalhas").getQuantidadeAtual(), "a devolução não muda o stock real");
        assertEquals(10, quantidadeDe(artigo("Toalhas"), "PT1"));
        MovimentoStock devolucao = stockDAO.listarMovimentos(toalhas.getId()).get(0);
        assertEquals(TipoMovimento.DEVOLUCAO, devolucao.getTipo());
        assertEquals(reserva.getId(), devolucao.getIdReserva());
        assertEquals(205, devolucao.getNumeroQuarto());
        assertEquals("Reserva " + reserva.getId() + " · Quarto 205", devolucao.descreverReservaQuarto());
        assertEquals(1, stockDAO.listarSaidas().size(), "a devolução não é uma saída");
    }
}
