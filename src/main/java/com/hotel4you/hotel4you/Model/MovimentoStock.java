package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registo de uma entrada, utilização ou saída de stock, feito por um funcionário ou gestor.
 * <p>
 * S6-04: a saída de stock ({@link TipoMovimento#SAIDA}) leva sempre uma justificação (por exemplo,
 * "televisão avariada"); a utilização ({@link TipoMovimento#UTILIZACAO}) regista o consumo de produtos
 * consumíveis no check-out de uma reserva.
 * <p>
 * S9-08: um movimento pode indicar a reserva (e o quarto) a que pertence, para o histórico de cada produto
 * mostrar onde foi usado ({@link TipoMovimento#UTILIZACAO}) e devolvido ({@link TipoMovimento#DEVOLUCAO}).
 */
public class MovimentoStock {

    private final TipoMovimento tipo;
    private final int quantidade;
    private final LocalDateTime dataHora;
    private final Utilizador utilizador;
    private final Artigo artigo;
    private final String justificacao;
    private final Integer idReserva;
    private final Integer numeroQuarto;
    /** S10-02: origem das entradas (fornecedor e número da encomenda); {@code null} se não houver. */
    private String nomeFornecedor;
    private String numeroEncomenda;

    /** Tamanho máximo da justificação (coluna dbo.MovimentoStock.Justificacao). */
    public static final int MAX_JUSTIFICACAO = 200;

    /**
     * @param tipo       tipo de movimento
     * @param quantidade quantidade movimentada, pelo menos 1
     * @param dataHora   momento do registo
     * @param utilizador quem registou
     * @param artigo     artigo movimentado
     */
    public MovimentoStock(TipoMovimento tipo, int quantidade, LocalDateTime dataHora,
                          Utilizador utilizador, Artigo artigo) {
        this(tipo, quantidade, dataHora, utilizador, artigo, "");
    }

    /**
     * @param tipo         tipo de movimento
     * @param quantidade   quantidade movimentada, pelo menos 1
     * @param dataHora     momento do registo
     * @param utilizador   quem registou
     * @param artigo       artigo movimentado
     * @param justificacao motivo do movimento; obrigatório nas saídas, até {@value #MAX_JUSTIFICACAO} caracteres
     * @throws IllegalArgumentException se a quantidade for inferior a 1, se for uma saída sem justificação
     *                                  ou se a justificação for longa demais
     */
    public MovimentoStock(TipoMovimento tipo, int quantidade, LocalDateTime dataHora,
                          Utilizador utilizador, Artigo artigo, String justificacao) {
        this(tipo, quantidade, dataHora, utilizador, artigo, justificacao, null, null);
    }

    /**
     * Movimento ligado a uma reserva (S9-08), por exemplo o consumo ou a devolução no check-out.
     *
     * @param tipo         tipo de movimento
     * @param quantidade   quantidade movimentada, pelo menos 1
     * @param dataHora     momento do registo
     * @param utilizador   quem registou
     * @param artigo       artigo movimentado
     * @param justificacao motivo do movimento; obrigatório nas saídas, até {@value #MAX_JUSTIFICACAO} caracteres
     * @param idReserva    reserva a que o movimento pertence, ou {@code null} (um valor inferior a 1 conta como nenhuma)
     * @param numeroQuarto número do quarto da reserva, ou {@code null}
     * @throws IllegalArgumentException se a quantidade for inferior a 1, se for uma saída sem justificação
     *                                  ou se a justificação for longa demais
     */
    public MovimentoStock(TipoMovimento tipo, int quantidade, LocalDateTime dataHora,
                          Utilizador utilizador, Artigo artigo, String justificacao,
                          Integer idReserva, Integer numeroQuarto) {
        this.idReserva = idReserva != null && idReserva > 0 ? idReserva : null;
        this.numeroQuarto = numeroQuarto;
        String motivo = justificacao == null ? "" : justificacao.trim();
        if (tipo == TipoMovimento.SAIDA && motivo.isEmpty()) {
            throw new IllegalArgumentException("Indique a justificação da saída de stock (ex.: televisão avariada).");
        }
        if (motivo.length() > MAX_JUSTIFICACAO) {
            throw new IllegalArgumentException("A justificação não pode ter mais de " + MAX_JUSTIFICACAO + " caracteres.");
        }
        this.justificacao = motivo;
        if (quantidade <= 0) {
            throw new IllegalArgumentException("A quantidade deve ser pelo menos 1.");
        }
        this.tipo = Objects.requireNonNull(tipo, "O tipo de movimento é obrigatório.");
        this.quantidade = quantidade;
        this.dataHora = Objects.requireNonNull(dataHora, "A data/hora é obrigatória.");
        this.utilizador = Objects.requireNonNull(utilizador, "O utilizador é obrigatório.");
        this.artigo = Objects.requireNonNull(artigo, "O artigo é obrigatório.");
    }

    public TipoMovimento getTipo() {
        return tipo;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public Utilizador getUtilizador() {
        return utilizador;
    }

    public Artigo getArtigo() {
        return artigo;
    }

    /** @return o motivo do movimento (vazio nas entradas sem motivo) */
    public String getJustificacao() {
        return justificacao;
    }

    /** @return o número da reserva a que o movimento pertence, ou {@code null} se não é de nenhuma reserva */
    public Integer getIdReserva() {
        return idReserva;
    }

    /** @return o número do quarto da reserva, ou {@code null} se não se sabe */
    public Integer getNumeroQuarto() {
        return numeroQuarto;
    }

    /**
     * @return a reserva e o quarto do movimento para mostrar (ex.: "Reserva 12 · Quarto 205"), ou "-" se o
     *         movimento não é de nenhuma reserva (entradas e saídas manuais)
     */
    public String descreverReservaQuarto() {
        if (idReserva == null && numeroQuarto == null) {
            return "-";
        }
        String reserva = idReserva == null ? "" : "Reserva " + idReserva;
        String quarto = numeroQuarto == null ? "" : "Quarto " + numeroQuarto;
        return reserva.isEmpty() || quarto.isEmpty() ? reserva + quarto : reserva + " · " + quarto;
    }

    public void definirOrigem(String nomeFornecedor, String numeroEncomenda) {
        this.nomeFornecedor = nomeFornecedor;
        this.numeroEncomenda = numeroEncomenda;
    }

    public String getNomeFornecedor() {
        return nomeFornecedor;
    }

    public String getNumeroEncomenda() {
        return numeroEncomenda;
    }

    /** @return o fornecedor e a encomenda da entrada, ou "-" se o movimento não os tiver */
    public String descreverOrigem() {
        if (nomeFornecedor == null) {
            return "-";
        }
        if (numeroEncomenda == null) {
            return nomeFornecedor;
        }
        return nomeFornecedor + " · Encomenda " + numeroEncomenda;
    }

    /** Soma as quantidades de uma lista de movimentos. */
    public static int somarQuantidades(List<MovimentoStock> movimentos) {
        int total = 0;
        for (MovimentoStock movimento : movimentos) {
            total += movimento.getQuantidade();
        }
        return total;
    }

    /** Soma as entradas de cada fornecedor (ex.: A = 100 e B = 100). */
    public static Map<String, Integer> somarPorFornecedor(List<MovimentoStock> entradas) {
        Map<String, Integer> totais = new LinkedHashMap<>();
        for (MovimentoStock entrada : entradas) {
            String nome = entrada.getNomeFornecedor();
            if (nome == null) {
                nome = "Fornecedor desconhecido";
            }
            if (totais.containsKey(nome)) {
                totais.put(nome, totais.get(nome) + entrada.getQuantidade());
            } else {
                totais.put(nome, entrada.getQuantidade());
            }
        }
        return totais;
    }
}
