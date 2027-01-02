package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.ImpostoLinha;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.Montante;
import com.hotel4you.hotel4you.Model.encomenda.PrecoUnitario;
import com.hotel4you.hotel4you.Model.encomenda.Quantidade;
import com.hotel4you.hotel4you.Model.enums.UnidadeMedida;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** S10-05: aviso de encomenda com data futura (passada, de hoje e futura). */
class EncomendaDataFuturaTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 27);

    private static boolean avisaNaLista(LocalDate dataEncomenda) {
        ImportacaoFornecedor importacao = new ImportacaoFornecedor(
                new Fornecedor(1, "ProductHero", "11PT920", ""), "f.xml", "OC1", HOJE.atTime(10, 0));
        importacao.definirCabecalho(dataEncomenda, "EUR", null, null, null);
        return importacao.temDataFutura();
    }

    @Test
    void passadaEDeHojeNaoAvisam() {
        assertFalse(EncomendaFornecedor.dataFutura(HOJE.minusDays(1), HOJE));
        assertFalse(EncomendaFornecedor.dataFutura(HOJE, HOJE));
        assertFalse(avisaNaLista(HOJE.minusDays(1)));
        assertFalse(avisaNaLista(HOJE));
    }

    @Test
    void futuraAvisa() {
        assertTrue(EncomendaFornecedor.dataFutura(HOJE.plusDays(1), HOJE));
        assertTrue(avisaNaLista(HOJE.plusDays(1)));
    }

    @Test
    void avisosDaEncomendaIncluemADataFutura() {
        Montante um = new Montante(java.math.BigDecimal.ONE, "EUR");
        LinhaEncomenda linha = new LinhaEncomenda(1, "COD1", "Supplier", "Produto",
                new Quantidade("Count", 1, UnidadeMedida.UNIDADE), java.util.List.of(),
                new PrecoUnitario(um, 1, UnidadeMedida.UNIDADE),
                new ImpostoLinha("Tax", 1, um, "VAT", 0, um, "PT"), um);
        EncomendaFornecedor futura = new EncomendaFornecedor("OC1", HOJE.plusDays(1), null,
                java.util.List.of(linha));
        EncomendaFornecedor deHoje = new EncomendaFornecedor("OC1", HOJE, null, java.util.List.of(linha));
        assertTrue(futura.avisos(HOJE).stream().anyMatch(a -> a.contains("data futura")));
        assertTrue(deHoje.avisos(HOJE).stream().noneMatch(a -> a.contains("data futura")));
    }

    @Test
    void importacaoAntigaSemDataNaoAvisa() {
        assertFalse(avisaNaLista(null));
    }
}
