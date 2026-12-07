package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Sugestão ou queixa de um cliente (S8-02).
 * <p>
 * O rececionista (ou o gestor) regista-a associada a um cliente e, se existir, a uma reserva desse cliente.
 * O gestor consulta-as, coloca-as em análise e marca-as como tratadas. As regras estão aqui:
 * <ul>
 *   <li>uma sugestão ou queixa nova tem tipo, cliente, descrição ({@value #MIN_DESCRICAO} a
 *       {@value #MAX_DESCRICAO} caracteres) e quem a registou; a reserva, se existir, é do mesmo cliente;</li>
 *   <li>fica {@link EstadoSugestao#ABERTA}; só uma aberta pode passar a {@link EstadoSugestao#EM_ANALISE};</li>
 *   <li>marcar como tratada ({@link EstadoSugestao#RESOLVIDA}) guarda quando e quem a tratou; uma tratada
 *       não volta a ser tratada.</li>
 * </ul>
 */
public class SugestaoQueixa {

    /** Tamanho mínimo da descrição (caracteres). */
    public static final int MIN_DESCRICAO = 5;
    /** Tamanho máximo da descrição (o mesmo da coluna {@code Descricao} da base de dados). */
    public static final int MAX_DESCRICAO = 1000;

    private int id;
    private final TipoSugestao tipo;
    private final String descricao;
    private final LocalDateTime dataHora;
    private final Cliente cliente;
    private final Integer idReserva;
    private final int idRegistadaPor;
    private final String registadaPor;
    private EstadoSugestao estado;
    private LocalDateTime dataTratamento;
    private Integer idTratadaPor;
    private String tratadaPor;

    /**
     * Sugestão ou queixa como está guardada (usado pelo DAO ao ler da base de dados).
     *
     * @param id             identificador
     * @param tipo           sugestão ou queixa
     * @param descricao      o que o cliente disse
     * @param dataHora       quando foi registada
     * @param estado         aberta, em análise ou tratada
     * @param cliente        cliente; pode ser {@code null} nos registos antigos, anteriores à S8-02
     * @param idReserva      reserva do cliente a que se refere, ou {@code null}
     * @param idRegistadaPor utilizador que a registou
     * @param registadaPor   nome de quem a registou
     * @param dataTratamento quando foi tratada, ou {@code null}
     * @param idTratadaPor   utilizador que a tratou, ou {@code null}
     * @param tratadaPor     nome de quem a tratou, ou {@code null}
     */
    public SugestaoQueixa(int id, TipoSugestao tipo, String descricao, LocalDateTime dataHora, EstadoSugestao estado,
                          Cliente cliente, Integer idReserva, int idRegistadaPor, String registadaPor,
                          LocalDateTime dataTratamento, Integer idTratadaPor, String tratadaPor) {
        this.id = id;
        this.tipo = Objects.requireNonNull(tipo, "O tipo é obrigatório.");
        this.descricao = Objects.requireNonNull(descricao, "A descrição é obrigatória.");
        this.dataHora = Objects.requireNonNull(dataHora, "A data é obrigatória.");
        this.estado = Objects.requireNonNull(estado, "O estado é obrigatório.");
        this.cliente = cliente;
        this.idReserva = idReserva;
        this.idRegistadaPor = idRegistadaPor;
        this.registadaPor = registadaPor;
        this.dataTratamento = dataTratamento;
        this.idTratadaPor = idTratadaPor;
        this.tratadaPor = tratadaPor;
    }

    /**
     * Regista uma sugestão ou queixa nova, aberta.
     *
     * @param tipo      sugestão ou queixa
     * @param cliente   cliente que a fez
     * @param reserva   reserva do cliente a que se refere, ou {@code null} se não houver
     * @param descricao o que o cliente disse
     * @param quem      utilizador que a regista
     * @param quando    momento do registo
     * @return a sugestão ou queixa, ainda por guardar (id 0)
     * @throws IllegalArgumentException se algum dado for inválido ou a reserva for de outro cliente
     */
    public static SugestaoQueixa registar(TipoSugestao tipo, Cliente cliente, Reserva reserva, String descricao,
                                          Utilizador quem, LocalDateTime quando) {
        if (tipo == null) {
            throw new IllegalArgumentException("Escolha se é uma sugestão ou uma queixa.");
        }
        if (cliente == null) {
            throw new IllegalArgumentException("Escolha o cliente.");
        }
        String texto = descricao == null ? "" : descricao.trim();
        if (texto.length() < MIN_DESCRICAO) {
            throw new IllegalArgumentException("Descreva a " + tipo.getNome().toLowerCase()
                    + " (pelo menos " + MIN_DESCRICAO + " caracteres).");
        }
        if (texto.length() > MAX_DESCRICAO) {
            throw new IllegalArgumentException("A descrição não pode ter mais de " + MAX_DESCRICAO + " caracteres.");
        }
        if (reserva != null && reserva.getCliente().getId() != cliente.getId()) {
            throw new IllegalArgumentException("A reserva n.º " + reserva.getId() + " não é de " + cliente.getNome() + ".");
        }
        Objects.requireNonNull(quem, "Inicie sessão.");
        return new SugestaoQueixa(0, tipo, texto, Objects.requireNonNull(quando), EstadoSugestao.ABERTA, cliente,
                reserva == null ? null : reserva.getId(), quem.getId(), quem.getNome(), null, null, null);
    }

    /**
     * O gestor começa a tratar da sugestão ou queixa.
     *
     * @throws IllegalStateException se não estiver aberta
     */
    public void colocarEmAnalise() {
        if (estado != EstadoSugestao.ABERTA) {
            throw new IllegalStateException("Só uma " + tipo.getNome().toLowerCase() + " aberta pode passar a "
                    + "em análise (está " + estado.getNome().toLowerCase() + ").");
        }
        estado = EstadoSugestao.EM_ANALISE;
    }

    /**
     * Marca a sugestão ou queixa como tratada, guardando quando e quem a tratou.
     *
     * @param quem   utilizador que a tratou
     * @param quando momento em que foi tratada
     * @throws IllegalStateException se já estiver tratada
     */
    public void marcarComoTratada(Utilizador quem, LocalDateTime quando) {
        if (estaTratada()) {
            throw new IllegalStateException("Esta " + tipo.getNome().toLowerCase() + " já está tratada.");
        }
        Objects.requireNonNull(quem, "Inicie sessão.");
        estado = EstadoSugestao.RESOLVIDA;
        dataTratamento = Objects.requireNonNull(quando);
        idTratadaPor = quem.getId();
        tratadaPor = quem.getNome();
    }

    /** @return {@code true} se já foi tratada */
    public boolean estaTratada() {
        return estado == EstadoSugestao.RESOLVIDA;
    }

    /**
     * Diz se passa nos filtros da consulta do gestor.
     *
     * @param tipoFiltro   tipo pedido, ou {@code null} para todos
     * @param estadoFiltro estado pedido, ou {@code null} para todos
     * @return {@code true} se corresponde aos dois filtros
     */
    public boolean corresponde(TipoSugestao tipoFiltro, EstadoSugestao estadoFiltro) {
        return (tipoFiltro == null || tipo == tipoFiltro) && (estadoFiltro == null || estado == estadoFiltro);
    }

    public int getId() {
        return id;
    }

    /** Usado pelo DAO ao guardar pela primeira vez. */
    public void setId(int id) {
        this.id = id;
    }

    public TipoSugestao getTipo() {
        return tipo;
    }

    public String getDescricao() {
        return descricao;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public EstadoSugestao getEstado() {
        return estado;
    }

    /** @return o cliente, ou {@code null} num registo antigo sem cliente */
    public Cliente getCliente() {
        return cliente;
    }

    /** @return a reserva a que se refere, ou {@code null} */
    public Integer getIdReserva() {
        return idReserva;
    }

    public int getIdRegistadaPor() {
        return idRegistadaPor;
    }

    public String getRegistadaPor() {
        return registadaPor;
    }

    /** @return quando foi tratada, ou {@code null} */
    public LocalDateTime getDataTratamento() {
        return dataTratamento;
    }

    /** @return o utilizador que a tratou, ou {@code null} */
    public Integer getIdTratadaPor() {
        return idTratadaPor;
    }

    /** @return o nome de quem a tratou, ou {@code null} */
    public String getTratadaPor() {
        return tratadaPor;
    }
}
