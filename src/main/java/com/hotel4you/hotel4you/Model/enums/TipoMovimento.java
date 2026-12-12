package com.hotel4you.hotel4you.Model.enums;

/**
 * Tipo de movimento de stock: entrada, utilização e saída (enunciado, secção 2) e, desde a S9-08,
 * a devolução de um produto não consumível no check-out.
 */
public enum TipoMovimento {
    ENTRADA(true, true),
    UTILIZACAO(false, true),
    SAIDA(false, true),
    /** Produto não consumível que volta ao stock disponível no check-out: fica no histórico, o stock real não muda. */
    DEVOLUCAO(false, false);

    private final boolean aumentaStock;
    private final boolean alteraStock;

    TipoMovimento(boolean aumentaStock, boolean alteraStock) {
        this.aumentaStock = aumentaStock;
        this.alteraStock = alteraStock;
    }

    /** @return {@code true} se este movimento soma ao stock do artigo */
    public boolean aumentaStock() {
        return aumentaStock;
    }

    /**
     * @return {@code true} se este movimento muda o stock real do artigo; a devolução só fica registada
     *         no histórico (S9-08)
     */
    public boolean alteraStock() {
        return alteraStock;
    }
}
