package com.hotel4you.hotel4you.Model.enums;

/**
 * Estado de uma {@link com.hotel4you.hotel4you.Model.SugestaoQueixa} (S8-02). Os nomes das constantes são
 * os valores guardados na coluna {@code Estado} de {@code dbo.SugestaoReclamacao}.
 * <ul>
 *   <li>{@link #ABERTA}: registada, ainda ninguém lhe pegou;</li>
 *   <li>{@link #EM_ANALISE}: o gestor está a tratar dela;</li>
 *   <li>{@link #RESOLVIDA}: tratada (no ecrã aparece "Tratada").</li>
 * </ul>
 */
public enum EstadoSugestao {
    ABERTA("Aberta"),
    EM_ANALISE("Em análise"),
    RESOLVIDA("Tratada");

    private final String nome;

    EstadoSugestao(String nome) {
        this.nome = nome;
    }

    /**
     * @return o nome do estado, pronto para mostrar ao utilizador
     */
    public String getNome() {
        return nome;
    }

    @Override
    public String toString() {
        return nome;
    }
}
