package com.hotel4you.hotel4you.Model.enums;

/**
 * Tipo de uma {@link com.hotel4you.hotel4you.Model.SugestaoQueixa} (S8-02). Os nomes das constantes são
 * os valores guardados na coluna {@code Tipo} de {@code dbo.SugestaoReclamacao}.
 */
public enum TipoSugestao {
    SUGESTAO("Sugestão"),
    RECLAMACAO("Queixa");

    private final String nome;

    TipoSugestao(String nome) {
        this.nome = nome;
    }

    /**
     * @return o nome do tipo, pronto para mostrar ao utilizador
     */
    public String getNome() {
        return nome;
    }

    @Override
    public String toString() {
        return nome;
    }
}
