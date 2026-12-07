package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.ImpostoLinha;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.Montante;
import com.hotel4you.hotel4you.Model.encomenda.PrecoUnitario;
import com.hotel4you.hotel4you.Model.encomenda.Quantidade;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.UnidadeMedida;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência das encomendas de fornecedor e da conversão de caixas (S8-06): o {@link StockDAOSQL} guarda a
 * encomenda ({@code dbo.Encomenda} e {@code dbo.EncomendaLinha}) junto com a entrada de stock, e converte
 * produtos guardados em caixas para a unidade principal.
 * <p>
 * Complementa o {@link StockDAOSQLTest}, que cobre as entradas sem encomenda, as saídas e o histórico.
 */
class StockEncomendaDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 22, 9, 30, 0);
    private static final LocalDate DATA_ENCOMENDA = LocalDate.of(2026, 11, 20);

    private Utilizador gestor;
    private Fornecedor fornecedor;

    @BeforeEach
    void guardarGestorEFornecedor() {
        gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        fornecedor = guardarFornecedor("PT1");
    }

    // ---- dados dos testes -------------------------------------------------------------------------------

    private static Montante eur(String valor) {
        return new Montante(new BigDecimal(valor), "EUR");
    }

    /** Linha em unidades, com os valores do ficheiro iguais aos calculados (sem avisos). */
    private static LinhaEncomenda linha(int numero, String codigo, int quantidade, String preco, int taxa,
                                        String semTaxa, String valorTaxa, String total) {
        return new LinhaEncomenda(numero, codigo, "Agencia", "Produto " + numero,
                new Quantidade("Count", quantidade, UnidadeMedida.UNIDADE), List.of(),
                new PrecoUnitario(eur(preco), 1, UnidadeMedida.UNIDADE),
                new ImpostoLinha("Tax", 1, eur(semTaxa), "VAT", taxa, eur(valorTaxa), "PT"),
                eur(total));
    }

    /** Champô: 200 un a 3,49 EUR, IVA 23% (698,00 + 160,54 = 858,54). */
    private static LinhaEncomenda champo() {
        return linha(1, "CHAMPO", 200, "3.49", 23, "698.00", "160.54", "858.54");
    }

    /** Secador: 50 un a 29,99 EUR, IVA 23% (1499,50 + 344,89 = 1844,39). */
    private static LinhaEncomenda secador() {
        return linha(2, "SECADOR", 50, "29.99", 23, "1499.50", "344.89", "1844.39");
    }

    private static EncomendaFornecedor encomenda(String numero, LinhaEncomenda... linhas) {
        return new EncomendaFornecedor(numero, DATA_ENCOMENDA,
                new FornecedorEncomenda("PT1", "Fornecedor PT1", "Rua", "1", "Porto", "4000-032", "PT", "Portugal"),
                List.of(linhas));
    }

    private MovimentoStock entrada(String artigo, int quantidade) {
        return entrada(artigo, "un", quantidade);
    }

    private MovimentoStock entrada(String artigo, String unidade, int quantidade) {
        return new MovimentoStock(TipoMovimento.ENTRADA, quantidade, AGORA, gestor,
                new Artigo(0, artigo, unidade, 0));
    }

    // ---- leitura direta das tabelas (a mesma base de dados que os DAO usam) --------------------------------

    /** Executa um SELECT e devolve as linhas, com os nomes das colunas sem distinguir maiúsculas. */
    private static List<Map<String, Object>> consultar(String sql) throws SQLException {
        List<Map<String, Object>> linhas = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData meta = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> linha = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    linha.put(meta.getColumnLabel(i), rs.getObject(i));
                }
                linhas.add(linha);
            }
        }
        return linhas;
    }

    private static int contar(String tabela) throws SQLException {
        return ((Number) consultar("SELECT COUNT(*) AS Total FROM dbo." + tabela).get(0).get("Total")).intValue();
    }

    private static BigDecimal valor(Map<String, Object> linha, String coluna) {
        return new BigDecimal(String.valueOf(linha.get(coluna)));
    }

    private static int inteiro(Map<String, Object> linha, String coluna) {
        return ((Number) linha.get(coluna)).intValue();
    }

    // ---- encomenda --------------------------------------------------------------------------------------

    @Test
    void entradaComEncomendaGuardaOCabecalhoEAsLinhasComOsValoresCalculados() throws SQLException {
        stockDAO.registarEntrada(fornecedor, encomenda("OC-1", champo(), secador()),
                List.of(entrada("Champô", 200), entrada("Secador", 50)));

        List<Map<String, Object>> encomendas = consultar("SELECT * FROM dbo.Encomenda");
        assertEquals(1, encomendas.size());
        Map<String, Object> cabecalho = encomendas.get(0);
        assertEquals("OC-1", cabecalho.get("Numero"));
        assertEquals(DATA_ENCOMENDA.toString(), String.valueOf(cabecalho.get("DataEncomenda")));
        assertEquals(fornecedor.getId(), inteiro(cabecalho, "IdFornecedor"));
        assertEquals(gestor.getId(), inteiro(cabecalho, "IdUtilizador"));
        assertEquals("EUR", cabecalho.get("Moeda"));
        assertValor("2197.50", valor(cabecalho, "TotalLinhas"));
        assertValor("505.43", valor(cabecalho, "TotalTaxas"));
        assertValor("2702.93", valor(cabecalho, "TotalComTaxas"));

        List<Map<String, Object>> linhas = consultar(
                "SELECT * FROM dbo.EncomendaLinha WHERE IdEncomenda = " + inteiro(cabecalho, "IdEncomenda")
                        + " ORDER BY Numero");
        assertEquals(2, linhas.size());
        Map<String, Object> primeira = linhas.get(0);
        assertEquals(1, inteiro(primeira, "Numero"));
        assertEquals("CHAMPO", primeira.get("CodigoProduto"));
        assertEquals(artigo("Champô").getId(), inteiro(primeira, "IdArtigo"));
        assertEquals(200, inteiro(primeira, "Quantidade"));
        assertEquals("un", primeira.get("Unidade"));
        assertValor("3.49", valor(primeira, "PrecoUnitario"));
        assertEquals("un", primeira.get("UnidadePreco"));
        assertEquals(23, inteiro(primeira, "TaxaPercent"));
        assertValor("698.00", valor(primeira, "ValorSemTaxa"));
        assertValor("160.54", valor(primeira, "ValorTaxa"));
        assertValor("858.54", valor(primeira, "TotalLinha"));
        Map<String, Object> segunda = linhas.get(1);
        assertEquals("SECADOR", segunda.get("CodigoProduto"));
        assertEquals(artigo("Secador").getId(), inteiro(segunda, "IdArtigo"));
        assertValor("1844.39", valor(segunda, "TotalLinha"));
    }

    @Test
    void entradaComEncomendaGuardaOStockOMovimentoEOUltimoPrecoDoArtigo() throws SQLException {
        stockDAO.registarEntrada(fornecedor, encomenda("OC-1", champo(), secador()),
                List.of(entrada("Champô", 200), entrada("Secador", 50)));

        Artigo champo = artigo("Champô");
        assertEquals(200, champo.getQuantidadeAtual());
        assertEquals(fornecedor.getId(), champo.getFornecedor().getId());
        assertValor("3.49", champo.getPrecoUnitario());
        assertEquals("un", champo.getUnidadePreco());
        assertEquals(Integer.valueOf(23), champo.getTaxaPercentagem());
        assertValor("29.99", artigo("Secador").getPrecoUnitario());
        assertEquals(2, contar("MovimentoStock"));
    }

    @Test
    void segundaEncomendaSomaOStockEAtualizaOPrecoDoArtigo() throws SQLException {
        stockDAO.registarEntrada(fornecedor, encomenda("OC-1", champo()), List.of(entrada("Champô", 200)));
        LinhaEncomenda maisCaro = linha(1, "CHAMPO", 100, "3.99", 23, "399.00", "91.77", "490.77");

        stockDAO.registarEntrada(fornecedor, encomenda("OC-2", maisCaro), List.of(entrada("Champô", 100)));

        assertEquals(2, contar("Encomenda"));
        assertEquals(2, contar("EncomendaLinha"));
        assertEquals(1, stockDAO.listarArtigos().size());
        assertEquals(300, artigo("Champô").getQuantidadeAtual());
        assertValor("3.99", artigo("Champô").getPrecoUnitario());
    }

    @Test
    void entradaSemEncomendaNaoGuardaEncomendaNemPreco() throws SQLException {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Champô", 20)));

        assertEquals(0, contar("Encomenda"));
        assertEquals(0, contar("EncomendaLinha"));
        assertNull(artigo("Champô").getPrecoUnitario());
    }

    @Test
    void entradasDiferentesDasLinhasDaEncomendaNaoSaoGuardadas() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> stockDAO.registarEntrada(fornecedor,
                encomenda("OC-1", champo(), secador()), List.of(entrada("Champô", 200))));

        assertEquals(0, contar("Encomenda"));
        assertEquals(0, contar("MovimentoStock"));
        assertTrue(stockDAO.listarArtigos().isEmpty());
    }

    @Test
    void linhaQueFalhaDesfazTodaAEntrada() throws SQLException {
        // Duas linhas com o mesmo número violam UQ_EncomendaLinha_Numero na segunda linha.
        LinhaEncomenda repetida = linha(1, "SECADOR", 50, "29.99", 23, "1499.50", "344.89", "1844.39");

        assertThrows(DAOException.class, () -> stockDAO.registarEntrada(fornecedor,
                encomenda("OC-1", champo(), repetida), List.of(entrada("Champô", 200), entrada("Secador", 50))));

        assertEquals(0, contar("Encomenda"));
        assertEquals(0, contar("EncomendaLinha"));
        assertEquals(0, contar("MovimentoStock"));
        assertTrue(stockDAO.listarArtigos().isEmpty());
    }

    // ---- conversão de caixas ----------------------------------------------------------------------------

    @Test
    void definirConversaoGuardaAsUnidadesPorCaixaSemMudarOStock() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 40);
        Artigo almofadas = guardarArtigo("Almofadas", 5);

        stockDAO.guardarConversaoCaixa(toalhas.getId(), 10, false);

        Artigo lido = artigo("Toalhas");
        assertEquals(Integer.valueOf(10), lido.getUnidadesPorCaixa());
        assertEquals(40, lido.getQuantidadeAtual());
        assertEquals("un", lido.getUnidade());
        assertNull(artigo("Almofadas").getUnidadesPorCaixa());
        assertEquals(almofadas.getQuantidadeAtual(), artigo("Almofadas").getQuantidadeAtual());
    }

    @Test
    void converterCaixasPassaOStockEAsQuantidadesDeUsoParaUnidades() throws SQLException {
        stockDAO.registarEntrada(fornecedor, List.of(entrada("Toalhas", "cx", 5)));
        Artigo emCaixas = artigo("Toalhas");
        assertTrue(emCaixas.estaEmCaixas());
        Quarto quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        bd.executar("INSERT INTO dbo.QuartoProduto (IdQuarto, IdArtigo, Quantidade) VALUES ("
                + quarto.getId() + ", " + emCaixas.getId() + ", 2)");

        stockDAO.guardarConversaoCaixa(emCaixas.getId(), 10, true);

        Artigo convertido = artigo("Toalhas");
        assertEquals("un", convertido.getUnidade());
        assertEquals(50, convertido.getQuantidadeAtual());
        assertEquals(Integer.valueOf(10), convertido.getUnidadesPorCaixa());
        assertEquals(20, quartoDAO.procurarPorId(quarto.getId()).orElseThrow().getProdutos().get(0).getQuantidade());
        assertEquals(50, inteiro(consultar("SELECT Quantidade FROM dbo.MovimentoStock").get(0), "Quantidade"));
    }

    @Test
    void converterUmArtigoQueJaEstaEmUnidadesFalhaENadaMuda() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 40);

        assertThrows(DAOException.class, () -> stockDAO.guardarConversaoCaixa(toalhas.getId(), 10, true));

        Artigo lido = artigo("Toalhas");
        assertEquals(40, lido.getQuantidadeAtual());
        assertEquals("un", lido.getUnidade());
        assertNull(lido.getUnidadesPorCaixa());
    }

    @Test
    void conversaoDeArtigoQueNaoExisteFalha() {
        assertThrows(DAOException.class, () -> stockDAO.guardarConversaoCaixa(999, 10, false));
        assertThrows(DAOException.class, () -> stockDAO.guardarConversaoCaixa(999, 10, true));
    }
}
