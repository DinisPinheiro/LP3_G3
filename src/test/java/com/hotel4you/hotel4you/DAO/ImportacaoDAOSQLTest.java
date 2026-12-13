package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.LinhaImportacao;
import java.time.LocalDate;
import java.math.BigDecimal;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoImportacao;
import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link ImportacaoFornecedor} (S7-04): guardar o ficheiro enviado pelo fornecedor, lê-lo de
 * volta (cabeçalho e linhas) e guardar a decisão de aprovar ou rejeitar, no {@link ImportacaoDAOSQL}.
 */
class ImportacaoDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 20, 10, 15, 30);

    private final ImportacaoDAO importacaoDAO = new ImportacaoDAOSQL();
    private Fornecedor fornecedor;
    private Utilizador gestor;

    @BeforeEach
    void guardarFornecedorEGestor() {
        fornecedor = guardarFornecedor("PT1");
        gestor = guardarUtilizador("gestor", Perfil.GESTOR);
    }

    private ImportacaoFornecedor nova(String numero, FormatoFicheiro formato) {
        return new ImportacaoFornecedor(fornecedor, "encomenda" + numero + formato.getExtensao(), formato, numero,
                AGORA);
    }

    private static void assertMesmaImportacao(ImportacaoFornecedor esperada, ImportacaoFornecedor obtida) {
        assertEquals(esperada.getId(), obtida.getId());
        assertEquals(esperada.getFornecedor().getId(), obtida.getFornecedor().getId());
        assertEquals(esperada.getNomeFicheiro(), obtida.getNomeFicheiro());
        assertEquals(esperada.getNumeroEncomenda(), obtida.getNumeroEncomenda());
        assertEquals(esperada.getFormato(), obtida.getFormato());
        assertEquals(esperada.getEstado(), obtida.getEstado());
        assertEquals(esperada.getDataImportacao(), obtida.getDataImportacao());
    }

    @Test
    void inserirGuardaOFicheiroEAtribuiOIdGeradoPelaBaseDeDados() {
        ImportacaoFornecedor xml = importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));
        ImportacaoFornecedor json = importacaoDAO.inserir(nova("E2", FormatoFicheiro.JSON));

        assertTrue(xml.getId() > 0);
        assertTrue(json.getId() > xml.getId());
        assertMesmaImportacao(xml, importacaoDAO.procurarPorId(xml.getId()).orElseThrow());
        assertMesmaImportacao(json, importacaoDAO.procurarPorId(json.getId()).orElseThrow());
        assertEquals(FormatoFicheiro.JSON, importacaoDAO.procurarPorId(json.getId()).orElseThrow().getFormato());
    }

    @Test
    void ficheiroNovoFicaPendenteSemDecisao() {
        ImportacaoFornecedor guardada = importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));

        ImportacaoFornecedor lida = importacaoDAO.procurarPorId(guardada.getId()).orElseThrow();

        assertEquals(EstadoImportacao.PENDENTE, lida.getEstado());
        assertEquals(0, lida.getIdDecisor());
        assertEquals(null, lida.getDataDecisao());
    }

    @Test
    void obterFicheiroQueNaoExisteDevolveVazio() {
        assertTrue(importacaoDAO.procurarPorId(999).isEmpty());
    }

    @Test
    void aprovarGuardaOEstadoODecisorEAData() {
        ImportacaoFornecedor guardada = importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));
        LocalDateTime decisao = AGORA.plusHours(2);

        guardada.aprovar(gestor, decisao);
        importacaoDAO.guardarDecisao(guardada);

        ImportacaoFornecedor lida = importacaoDAO.procurarPorId(guardada.getId()).orElseThrow();
        assertEquals(EstadoImportacao.APROVADO, lida.getEstado());
        assertEquals(gestor.getId(), lida.getIdDecisor());
        assertEquals(decisao, lida.getDataDecisao());
    }

    @Test
    void rejeitarGuardaOEstado() {
        ImportacaoFornecedor guardada = importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));

        guardada.rejeitar(gestor, AGORA.plusHours(1));
        importacaoDAO.guardarDecisao(guardada);

        assertEquals(EstadoImportacao.REJEITADO,
                importacaoDAO.procurarPorId(guardada.getId()).orElseThrow().getEstado());
    }

    @Test
    void ficheiroJaDecididoNaoPodeSerDecididoOutraVez() {
        ImportacaoFornecedor guardada = importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));
        guardada.aprovar(gestor, AGORA.plusHours(1));
        importacaoDAO.guardarDecisao(guardada);

        ImportacaoFornecedor outraLeitura = importacaoDAO.procurarPorId(guardada.getId()).orElseThrow();
        ImportacaoFornecedor emConflito = new ImportacaoFornecedor(guardada.getId(), fornecedor,
                outraLeitura.getNomeFicheiro(), outraLeitura.getFormato(), outraLeitura.getNumeroEncomenda(),
                AGORA, EstadoImportacao.REJEITADO, gestor.getId(), AGORA.plusHours(3));

        assertThrows(DAOException.class, () -> importacaoDAO.guardarDecisao(emConflito));
        assertEquals(EstadoImportacao.APROVADO,
                importacaoDAO.procurarPorId(guardada.getId()).orElseThrow().getEstado());
    }

    @Test
    void listarFiltraPorEstadoEDevolveOsMaisRecentesPrimeiro() {
        ImportacaoFornecedor primeira = importacaoDAO.inserir(new ImportacaoFornecedor(fornecedor, "a.xml",
                FormatoFicheiro.XML, "E1", AGORA));
        ImportacaoFornecedor segunda = importacaoDAO.inserir(new ImportacaoFornecedor(fornecedor, "b.xml",
                FormatoFicheiro.XML, "E2", AGORA.plusDays(1)));
        primeira.aprovar(gestor, AGORA.plusHours(1));
        importacaoDAO.guardarDecisao(primeira);

        List<ImportacaoFornecedor> todas = importacaoDAO.listar(null);
        List<ImportacaoFornecedor> pendentes = importacaoDAO.listar(EstadoImportacao.PENDENTE);

        assertEquals(2, todas.size());
        assertEquals(segunda.getId(), todas.get(0).getId());
        assertEquals(1, pendentes.size());
        assertEquals(segunda.getId(), pendentes.get(0).getId());
        assertEquals(1, importacaoDAO.listar(EstadoImportacao.APROVADO).size());
        assertTrue(importacaoDAO.listar(EstadoImportacao.REJEITADO).isEmpty());
    }

    @Test
    void listarDoFornecedorDevolveSoOsFicheirosDesseFornecedor() {
        Fornecedor outro = guardarFornecedor("PT2");
        importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));
        importacaoDAO.inserir(new ImportacaoFornecedor(outro, "x.xml", FormatoFicheiro.XML, "E9", AGORA));

        assertEquals(1, importacaoDAO.listarDoFornecedor(fornecedor.getId()).size());
        assertEquals(1, importacaoDAO.listarDoFornecedor(outro.getId()).size());
        assertTrue(importacaoDAO.listarDoFornecedor(999).isEmpty());
    }

    @Test
    void listarSemFicheirosDevolveListaVazia() {
        assertTrue(importacaoDAO.listar(null).isEmpty());
    }

    @Test
    void mesmaEncomendaDoMesmoFornecedorNaoEGuardadaOutraVez() {
        importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));

        DAOException erro = assertThrows(DAOException.class,
                () -> importacaoDAO.inserir(nova("E1", FormatoFicheiro.JSON)));

        assertTrue(erro.getMessage().contains("já foi enviada por este fornecedor"));
        assertEquals(1, importacaoDAO.listar(null).size());
    }

    @Test
    void mesmoNumeroDeEncomendaDeOutroFornecedorEAceite() {
        Fornecedor outro = guardarFornecedor("PT2");
        importacaoDAO.inserir(nova("E1", FormatoFicheiro.XML));

        importacaoDAO.inserir(new ImportacaoFornecedor(outro, "x.xml", FormatoFicheiro.XML, "E1", AGORA));

        assertEquals(2, importacaoDAO.listar(null).size());
    }

    private static LinhaImportacao linha(int numero, String codigo) {
        BigDecimal dez = new BigDecimal("10.00");
        return new LinhaImportacao(numero, codigo, "Toalha", 5, "un", new BigDecimal("2.0000"), 1, "un", 0,
                dez, BigDecimal.ZERO, dez);
    }

    @Test
    void inserirGuardaOCabecalhoEAsLinhas() {
        ImportacaoFornecedor nova = nova("E1", FormatoFicheiro.XML);
        BigDecimal total = new BigDecimal("20.00");
        nova.definirCabecalho(LocalDate.of(2026, 11, 19), "EUR", total, BigDecimal.ZERO, total);
        nova.getLinhas().add(linha(1, "A1"));
        nova.getLinhas().add(linha(2, "A2"));

        importacaoDAO.inserir(nova);

        ImportacaoFornecedor lida = importacaoDAO.procurarPorId(nova.getId()).orElseThrow();
        assertEquals(LocalDate.of(2026, 11, 19), lida.getDataEncomenda());
        assertEquals("EUR", lida.getMoeda());
        assertEquals(0, total.compareTo(lida.getTotalComTaxas()));
        List<LinhaImportacao> linhas = importacaoDAO.listarLinhas(nova.getId());
        assertEquals(2, linhas.size());
        assertEquals("A2", linhas.get(1).getCodigoProduto());
    }

    @Test
    void seUmaLinhaFalharNemOCabecalhoFicaGuardado() {
        ImportacaoFornecedor nova = nova("E1", FormatoFicheiro.XML);
        nova.getLinhas().add(linha(1, "A1"));
        nova.getLinhas().add(linha(2, null));   // o código é obrigatório na tabela

        assertThrows(DAOException.class, () -> importacaoDAO.inserir(nova));

        assertTrue(importacaoDAO.listar(null).isEmpty());
    }
}
