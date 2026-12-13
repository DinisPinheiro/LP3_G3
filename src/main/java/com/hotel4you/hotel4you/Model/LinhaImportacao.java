package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;

import java.math.BigDecimal;

/** Uma linha de um ficheiro importado, tal como fica guardada na base de dados. */
public class LinhaImportacao {

    private final int numero;
    private final String codigoProduto;
    private final String descricao;
    private final int quantidade;
    private final String unidade;
    private final BigDecimal precoUnitario;
    private final int porQuantidade;
    private final String unidadePreco;
    private final int taxaPercent;
    private final BigDecimal valorSemTaxa;
    private final BigDecimal valorTaxa;
    private final BigDecimal totalLinha;

    public LinhaImportacao(int numero, String codigoProduto, String descricao, int quantidade, String unidade,
                           BigDecimal precoUnitario, int porQuantidade, String unidadePreco, int taxaPercent,
                           BigDecimal valorSemTaxa, BigDecimal valorTaxa, BigDecimal totalLinha) {
        this.numero = numero;
        this.codigoProduto = codigoProduto;
        this.descricao = descricao;
        this.quantidade = quantidade;
        this.unidade = unidade;
        this.precoUnitario = precoUnitario;
        this.porQuantidade = porQuantidade;
        this.unidadePreco = unidadePreco;
        this.taxaPercent = taxaPercent;
        this.valorSemTaxa = valorSemTaxa;
        this.valorTaxa = valorTaxa;
        this.totalLinha = totalLinha;
    }

    /** Cria a linha a guardar a partir da linha lida do XML ou do JSON. */
    public static LinhaImportacao de(LinhaEncomenda linha) {
        return new LinhaImportacao(linha.numero(), linha.codigoProduto(), linha.descricao(),
                linha.quantidade().valor(), linha.quantidade().unidade().getAbreviatura(),
                linha.precoUnitario().preco().valor(), linha.precoUnitario().porQuantidade(),
                linha.precoUnitario().unidade().getAbreviatura(), linha.imposto().percentagem(),
                linha.subtotalCalculado(), linha.taxaCalculada(), linha.totalCalculado());
    }

    public int getNumero() {
        return numero;
    }

    public String getCodigoProduto() {
        return codigoProduto;
    }

    public String getDescricao() {
        return descricao;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public String getUnidade() {
        return unidade;
    }

    public BigDecimal getPrecoUnitario() {
        return precoUnitario;
    }

    public int getPorQuantidade() {
        return porQuantidade;
    }

    public String getUnidadePreco() {
        return unidadePreco;
    }

    public int getTaxaPercent() {
        return taxaPercent;
    }

    public BigDecimal getValorSemTaxa() {
        return valorSemTaxa;
    }

    public BigDecimal getValorTaxa() {
        return valorTaxa;
    }

    public BigDecimal getTotalLinha() {
        return totalLinha;
    }
}
