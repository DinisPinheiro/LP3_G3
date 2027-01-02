package com.hotel4you.hotel4you.Controller;

import java.time.LocalDateTime;
import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.API.ParkingApiException;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.DAO.ClienteDAO;
import com.hotel4you.hotel4you.DAO.QuartoDAO;
import com.hotel4you.hotel4you.DAO.ReservaDAO;
import com.hotel4you.hotel4you.DAO.ServicoDAO;
import com.hotel4you.hotel4you.DAO.StockDAO;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.ReservaCriada;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.estacionamento.Estacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.LugarDisponivel;
import com.hotel4you.hotel4you.Model.estacionamento.PedidoEstacionamento;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Criação, consulta, cancelamento e eliminação de reservas na receção.
 * <p>
 * Só o rececionista e o gestor (que tem as permissões do rececionista) podem usar este controller.
 * O rececionista cancela reservas mas não as apaga (o histórico fica guardado); o gestor apaga
 * reservas, mas a regra "só sem check-in" é aplicada pelo model e pelo DAO, não por este controller.
 * Uma reserva só é criada se o quarto estiver disponível no período pedido. A reserva fica
 * guardada com o cliente, o quarto, as datas, o valor total estimado e o estado
 * {@code PENDENTE} (reservado, à espera de check-in).
 * <p>
 * Na criação podem juntar-se serviços, extras e produtos do stock, com a quantidade (S5-06). O total
 * é calculado pelo model ({@link Reserva#calcularTotal()}) e os preços em vigor ficam guardados na
 * reserva (S5-09).
 * <p>
 */
public class GestaoReservasController {

    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ReservaDAO reservaDAO;
    private final ClienteDAO clienteDAO;
    private final QuartoDAO quartoDAO;
    private final ServicoDAO servicoDAO;
    private final StockDAO stockDAO;
    private final Sessao sessao;
    /** API de estacionamento (S10-08 e S10-09); {@code null} se não for usada. */
    private final ParkingApi parking;
    private final CicloTicket cicloTicket;

    /**
     * @param reservaDAO onde as reservas são guardadas
     * @param clienteDAO onde os clientes estão guardados
     * @param quartoDAO  onde os quartos estão guardados
     * @param servicoDAO onde os serviços e extras estão guardados
     * @param stockDAO   onde os produtos do stock estão guardados
     * @param sessao     sessão com o utilizador autenticado
     */
    public GestaoReservasController(ReservaDAO reservaDAO, ClienteDAO clienteDAO, QuartoDAO quartoDAO,
                                    ServicoDAO servicoDAO, StockDAO stockDAO, Sessao sessao) {
        this(reservaDAO, clienteDAO, quartoDAO, servicoDAO, stockDAO, sessao, null);
    }

    /**
     * @param reservaDAO onde as reservas são guardadas
     * @param clienteDAO onde os clientes estão guardados
     * @param quartoDAO  onde os quartos estão guardados
     * @param servicoDAO onde os serviços e extras estão guardados
     * @param stockDAO   onde os produtos do stock estão guardados
     * @param sessao     sessão com o utilizador autenticado
     * @param parking    API de estacionamento (S10-08, S10-09 e S10-11)
     */
    public GestaoReservasController(ReservaDAO reservaDAO, ClienteDAO clienteDAO, QuartoDAO quartoDAO,
                                    ServicoDAO servicoDAO, StockDAO stockDAO, Sessao sessao, ParkingApi parking) {
        this.reservaDAO = Objects.requireNonNull(reservaDAO);
        this.clienteDAO = Objects.requireNonNull(clienteDAO);
        this.quartoDAO = Objects.requireNonNull(quartoDAO);
        this.servicoDAO = Objects.requireNonNull(servicoDAO);
        this.stockDAO = Objects.requireNonNull(stockDAO);
        this.sessao = Objects.requireNonNull(sessao);
        this.parking = parking;
        this.cicloTicket = new CicloTicket(parking);
    }

    /**
     * Consulta os quartos livres num período. Um quarto que sai no dia em que outra reserva
     * entra continua livre (a reserva ocupa as noites até à véspera da saída).
     *
     * @param tipo    tipo de quarto pretendido, ou {@code null} para qualquer tipo
     * @param entrada primeira noite
     * @param saida   dia de saída
     * @return os quartos disponíveis, ordenados por número
     * @throws IllegalArgumentException se as datas forem inválidas
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Quarto> consultarQuartosDisponiveis(TipoQuarto tipo, LocalDate entrada, LocalDate saida) {
        exigirRececao();
        validarDatas(entrada, saida);
        return quartoDAO.listarDisponiveis(tipo, entrada, saida);
    }

    /**
     * Consulta os serviços e extras que podem ser juntos a uma reserva (só os ativos).
     *
     * @return os serviços e extras ativos, com o valor e a forma de cobrança em vigor
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Servico> consultarServicosDisponiveis() {
        exigirRececao();
        return servicoDAO.listarAtivos();
    }

    /**
     * Consulta os produtos do stock que podem ser juntos a uma reserva: os que ainda têm stock
     * disponível (stock do hotel menos o que já está usado noutras reservas).
     *
     * @return os produtos com stock disponível, ordenados por nome
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Artigo> consultarProdutosDisponiveis() {
        exigirRececao();
        // S9-01: o filtro "com stock disponível" é feito no WHERE da consulta.
        return stockDAO.listarArtigosDisponiveis();
    }

    /**
     * Calcula o valor total estimado de uma estadia sem serviços nem extras.
     *
     * @param quarto  quarto escolhido
     * @param entrada primeira noite
     * @param saida   dia de saída
     * @return o valor total estimado, com duas casas decimais
     * @throws IllegalArgumentException se o quarto for nulo ou as datas forem inválidas
     */
    public BigDecimal estimarValor(Quarto quarto, LocalDate entrada, LocalDate saida) {
        return estimarValor(quarto, entrada, saida, List.of());
    }

    /**
     * Calcula o valor total estimado de uma estadia: preço base do quarto, vista e serviços e extras
     * escolhidos. A conta é feita pelo model ({@link Reserva#calcularTotal(BigDecimal, long, List)}).
     *
     * @param quarto   quarto escolhido
     * @param entrada  primeira noite
     * @param saida    dia de saída
     * @param servicos serviços e extras escolhidos, com a quantidade
     * @return o valor total estimado, com duas casas decimais
     * @throws IllegalArgumentException se o quarto for nulo ou as datas forem inválidas
     */
    public BigDecimal estimarValor(Quarto quarto, LocalDate entrada, LocalDate saida, List<ConsumoServico> servicos) {
        return estimarValor(quarto, entrada, saida, servicos, null);
    }

    /**
     * Igual a {@link #estimarValor(Quarto, LocalDate, LocalDate, List)}, mais o lugar de estacionamento (S10-09).
     *
     * @param quarto   quarto escolhido
     * @param entrada  primeira noite
     * @param saida    dia de saída
     * @param servicos serviços e extras escolhidos, com a quantidade
     * @param lugar    lugar de estacionamento, ou {@code null} sem estacionamento
     * @return o valor total estimado, com duas casas decimais
     * @throws IllegalArgumentException se o quarto for nulo ou as datas forem inválidas
     */
    public BigDecimal estimarValor(Quarto quarto, LocalDate entrada, LocalDate saida, List<ConsumoServico> servicos,
                                   Lugar lugar) {
        if (quarto == null) {
            throw new IllegalArgumentException("Escolha um quarto.");
        }
        validarDatas(entrada, saida);
        long noites = ChronoUnit.DAYS.between(entrada, saida);
        return Reserva.calcularTotal(quarto.precoNoite(), noites, servicos)
                .add(Estacionamento.valor(lugar, noites)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Cria uma reserva sem serviços nem produtos (ver
     * {@link #criarReserva(Cliente, Quarto, LocalDate, LocalDate, List, List)}).
     *
     * @param cliente cliente que reserva (tem de estar registado)
     * @param quarto  quarto pretendido (tem de estar ativo e livre no período)
     * @param entrada primeira noite
     * @param saida   dia de saída (depois da entrada)
     * @return a reserva guardada, já com identificador
     * @throws IllegalArgumentException se algum dado for inválido
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public Reserva criarReserva(Cliente cliente, Quarto quarto, LocalDate entrada, LocalDate saida) {
        return criarReserva(cliente, quarto, entrada, saida, List.of(), List.of());
    }

    /**
     * Cria uma reserva para um cliente num quarto disponível, com os serviços, extras e produtos
     * escolhidos. A reserva fica no estado {@code PENDENTE} (reservado, pendente de check-in) e é
     * guardada na base de dados com o valor total estimado.
     * <p>
     * Os preços em vigor neste momento (preço base do quarto, vista e serviços) ficam guardados na
     * reserva. Confirma-se que há stock disponível dos produtos escolhidos, mas o stock só baixa no
     * check-in (S7-01).
     *
     * @param cliente  cliente que reserva (escolhido na lista de clientes registados)
     * @param quarto   quarto pretendido (escolhido entre os quartos disponíveis no período)
     * @param entrada  primeira noite
     * @param saida    dia de saída (depois da entrada)
     * @param servicos serviços e extras escolhidos, com a quantidade (têm de estar ativos)
     * @param produtos produtos do stock escolhidos, com a quantidade (tem de haver stock disponível)
     * @return a reserva guardada, já com identificador
     * @throws IllegalArgumentException se as datas forem inválidas, se o quarto já estiver reservado
     *                                  no período, se um serviço já não estiver disponível ou se não
     *                                  houver stock suficiente de um produto
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public Reserva criarReserva(Cliente cliente, Quarto quarto, LocalDate entrada, LocalDate saida,
                                List<ConsumoServico> servicos, List<ProdutoReserva> produtos) {
        return reservaDAO.inserir(prepararReserva(cliente, quarto, entrada, saida, servicos, produtos));
    }

    /**
     * S10-09: cria uma reserva com um lugar de estacionamento. O ticket é criado na API antes de a reserva ser
     * guardada, porque a reserva guarda o ticket ID.
     * <ul>
     *     <li>Se a API falhar ou não devolver o ticket ID, a reserva é criada sem lugar e com um aviso.</li>
     *     <li>Se a reserva não puder ser guardada, o ticket é eliminado.</li>
     * </ul>
     *
     * @param cliente  cliente que reserva
     * @param quarto   quarto pretendido
     * @param entrada  primeira noite
     * @param saida    dia de saída
     * @param servicos serviços e extras escolhidos
     * @param produtos produtos do stock escolhidos
     * @param pedido   lugar e matrícula, ou {@code null} sem estacionamento
     * @return a reserva guardada, com o código QR do ticket ou o aviso de que ficou sem lugar
     * @throws IllegalArgumentException como em {@link #criarReserva(Cliente, Quarto, LocalDate, LocalDate, List, List)},
     *                                  ou se o lugar já não estiver livre nesse período
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public ReservaCriada criarReserva(Cliente cliente, Quarto quarto, LocalDate entrada, LocalDate saida,
                                      List<ConsumoServico> servicos, List<ProdutoReserva> produtos,
                                      PedidoEstacionamento pedido) {
        Reserva reserva = prepararReserva(cliente, quarto, entrada, saida, servicos, produtos);
        if (pedido == null) {
            return new ReservaCriada(reservaDAO.inserir(reserva), null, null);
        }
        TicketComQr ticket;
        try {
            ticket = criarTicket(reserva, pedido);
        } catch (ParkingApiException e) {
            return new ReservaCriada(reservaDAO.inserir(reserva), null,
                    "A reserva ficou sem lugar de estacionamento. " + e.getMessage());
        }
        try {
            return new ReservaCriada(reservaDAO.inserir(reserva), ticket.qr(), null);
        } catch (RuntimeException e) {
            try {
                parking.eliminarTicket(ticket.ticket().id());
            } catch (ParkingApiException limpeza) {
                e.addSuppressed(limpeza);   // o erro a mostrar é o original
            }
            throw e;
        }
    }

    /** Confirma que o lugar continua livre, cria o ticket na API e associa-o à reserva. */
    private TicketComQr criarTicket(Reserva reserva, PedidoEstacionamento pedido) {
        LocalDate entrada = reserva.getDataEntrada();
        LocalDate saida = reserva.getDataSaida();
        Lugar lugar = consultarLugares(entrada, saida).stream()
                .filter(l -> l.livre() && l.lugar().codigo().equals(pedido.lugar()))
                .map(LugarDisponivel::lugar)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("O lugar " + pedido.lugar()
                        + " já não está livre nesse período. Escolha outro."));
        TicketComQr criado = parking.criarTicket(new Ticket(null, String.valueOf(reserva.getCliente().getId()),
                pedido.matricula(), Estacionamento.inicio(entrada), Estacionamento.fim(saida), lugar.codigo(), true));
        if (criado == null || criado.ticket().id() == null) {
            throw new ParkingApiException(ParkingApiException.Motivo.RESPOSTA_INVALIDA,
                    "A API de estacionamento não devolveu o ticket ID.", null);
        }
        reserva.atribuirEstacionamento(criado.ticket().id(), Estacionamento.valor(lugar, reserva.getNoites()));
        return criado;
    }

    /**
     * S10-08: consulta os lugares de estacionamento, com o estado no período da reserva e o valor por noite.
     * A regra está em {@link Estacionamento#disponibilidade}.
     *
     * @param entrada dia de entrada
     * @param saida   dia de saída
     * @return todos os lugares do hotel, livres e ocupados
     * @throws IllegalArgumentException se as datas forem inválidas
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws ParkingApiException      se a API falhar
     */
    public List<LugarDisponivel> consultarLugares(LocalDate entrada, LocalDate saida) {
        exigirRececao();
        validarDatas(entrada, saida);
        ParkingApi api = CicloTicket.exigir(parking);
        return Estacionamento.disponibilidade(api.listarLugares(), api.listarTickets(), entrada, saida,
                LocalDate.now(Estacionamento.LISBOA));
    }

    /** Valida o pedido e cria a reserva em memória, com os preços em vigor, ainda por guardar. */
    private Reserva prepararReserva(Cliente cliente, Quarto quarto, LocalDate entrada, LocalDate saida,
                                    List<ConsumoServico> servicos, List<ProdutoReserva> produtos) {
        exigirRececao();
        validarDatas(entrada, saida);
        // O cliente e o quarto vêm do ecrã, que só deixa escolher clientes registados e quartos
        // ativos e livres (listarDisponiveis); aqui só se confirma a sobreposição de datas.
        if (reservaDAO.existeSobreposicao(quarto.getId(), entrada, saida)) {
            throw new IllegalArgumentException("O " + quarto + " não está disponível entre "
                    + entrada.format(FORMATO_DATA) + " e " + saida.format(FORMATO_DATA) + ".");
        }
        // Reserva nova: nasce com o estado PENDENTE e fica com os preços em vigor agora. O DAO volta
        // a confirmar a disponibilidade e o stock dentro da transação e guarda o valor total.
        return new Reserva(0, cliente, quarto, entrada, saida,
                comValoresEmVigor(servicos), comStockDisponivel(produtos));
    }

    /** Volta a ler cada serviço, para a reserva guardar o valor em vigor e não aceitar serviços desativados. */
    private List<ConsumoServico> comValoresEmVigor(List<ConsumoServico> servicos) {
        List<ConsumoServico> atuais = new ArrayList<>();
        for (ConsumoServico escolhido : servicos) {
            Servico servico = servicoDAO.procurarPorId(escolhido.getServico().getId())
                    .filter(Servico::isAtivo)
                    .orElseThrow(() -> new IllegalArgumentException("O serviço ou extra '"
                            + escolhido.getServico().getNome() + "' já não está disponível."));
            atuais.add(new ConsumoServico(servico, escolhido.getQuantidade(), LocalDate.now()));
        }
        return atuais;
    }

    /** Volta a ler o stock e confirma que há quantidade disponível para cada produto escolhido. */
    private List<ProdutoReserva> comStockDisponivel(List<ProdutoReserva> produtos) {
        if (produtos.isEmpty()) {
            return List.of();
        }
        Map<Integer, Artigo> stock = new HashMap<>();
        for (Artigo artigo : stockDAO.listarArtigos()) {
            stock.put(artigo.getId(), artigo);
        }
        Map<Integer, Integer> pedido = new HashMap<>();
        List<ProdutoReserva> atuais = new ArrayList<>();
        for (ProdutoReserva escolhido : produtos) {
            Artigo artigo = stock.get(escolhido.getArtigo().getId());
            if (artigo == null) {
                throw new IllegalArgumentException("O produto '" + escolhido.getArtigo().getNome()
                        + "' já não existe em stock.");
            }
            artigo.exigirUnidadePrincipal();   // S7-02: as reservas contam na unidade principal
            int total = pedido.merge(artigo.getId(), escolhido.getQuantidade(), Integer::sum);
            if (total > artigo.getQuantidadeDisponivel()) {
                throw new IllegalArgumentException("Stock insuficiente de '" + artigo.getNome() + "': há "
                        + artigo.getQuantidadeDisponivel() + " disponível(eis) e foram pedidos " + total + ".");
            }
            atuais.add(new ProdutoReserva(artigo, escolhido.getQuantidade()));
        }
        return atuais;
    }

    /**
     * Consulta todas as reservas guardadas, das mais recentes para as mais antigas.
     *
     * @return as reservas
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Reserva> consultarReservas() {
        return consultarReservas(null);
    }

    /**
     * Consulta as reservas guardadas, filtrando pelo nome do cliente, pelo número do quarto
     * ou pelo número da reserva.
     *
     * @param pesquisa texto a procurar; vazio ou nulo devolve todas
     * @return as reservas que correspondem à pesquisa
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Reserva> consultarReservas(String pesquisa) {
        exigirRececao();
        // S9-01: o filtro é feito no WHERE da consulta, não aqui.
        return reservaDAO.pesquisar(pesquisa);
    }

    /**
     * Cancela uma reserva a pedido do cliente. O estado passa a {@code CANCELADA}, o registo
     * fica guardado no histórico e o quarto volta a ficar disponível para esse período
     * (só as reservas pendentes ou com check-in ocupam o quarto). Se já tinha check-in, o stock é
     * reposto e o cartão desativado (ver {@link Reserva#cancelar(LocalDateTime, List, Utilizador)});
     * o estado, o cartão e o stock são guardados na mesma transação. Se tiver estacionamento, o ticket é
     * inutilizado (S10-11); se a API falhar, a reserva não é cancelada.
     *
     * @param idReserva identificador da reserva
     * @return a reserva cancelada
     * @throws IllegalArgumentException se a reserva não existir, já estiver cancelada ou já tiver check-out
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws ParkingApiException      se a API de estacionamento falhar
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public Reserva cancelarReserva(int idReserva) {
        exigirRececao();
        Reserva reserva = procurarReserva(idReserva);
        if (reserva.getEstado() == EstadoReserva.CANCELADA) {
            throw new IllegalArgumentException("A reserva n.º " + idReserva + " já está cancelada.");
        }
        if (reserva.getEstado() == EstadoReserva.CHECK_OUT) {
            throw new IllegalArgumentException("A reserva n.º " + idReserva
                    + " não pode ser cancelada porque o check-out já foi efetuado.");
        }
        EstadoReserva estadoAnterior = reserva.getEstado();
        List<Artigo> stock = estadoAnterior == EstadoReserva.CHECK_IN ? stockDAO.listarArtigos() : List.of();
        if (!sessao.getUtilizadorAtual().isPresent()) {
            throw new SecurityException("Inicie sessão.");
        }
        Utilizador quem = sessao.getUtilizadorAtual().get();
        Runnable inutilizarTicket = cicloTicket.inutilizar(reserva);
        List<MovimentoStock> consumidos = reserva.cancelar(LocalDateTime.now(), stock, quem);
        reservaDAO.cancelar(reserva, estadoAnterior, consumidos, inutilizarTicket);
        return reserva;
    }

    /**
     * Apaga o registo de uma reserva. Só o gestor pode apagar; o rececionista apenas cancela
     * e o histórico fica guardado.
     * <p>
     * O controller só verifica a <b>permissão</b>. A regra do check-in (só se apaga uma reserva
     * que nunca teve check-in) é do model ({@code Reserva.podeSerApagada()}) e é aplicada
     * pelo DAO em {@code ReservaDAO.remover}.
     * <p>
     * S10-11: se a reserva tiver estacionamento, o ticket é eliminado na API antes de a eliminação ser
     * confirmada na base de dados. Se a API falhar, a reserva não é apagada.
     *
     * @param idReserva identificador da reserva
     * @throws SecurityException   se o utilizador não for o gestor
     * @throws ParkingApiException se a API de estacionamento falhar
     * @throws com.hotel4you.hotel4you.DAO.DAOException se a reserva não existir, se já teve
     *                                                  check-in ou se não for possível apagar
     */
    public void apagarReserva(int idReserva) {
        Permissoes.exigirPerfil(sessao, "Apenas o gestor pode apagar reservas. "
                + "O rececionista pode cancelar, mas o registo fica guardado no histórico.", Perfil.GESTOR);
        Reserva reserva = reservaDAO.procurarPorId(idReserva).orElse(null);
        if (reserva == null || !reserva.podeSerApagada()) {
            reservaDAO.remover(idReserva);   // o DAO recusa e explica porquê; o ticket fica como está
            return;
        }
        reservaDAO.remover(idReserva, cicloTicket.eliminar(reserva));
    }

    /**
     * @return {@code true} se o utilizador autenticado pode apagar reservas (só o gestor)
     */
    public boolean podeApagarReservas() {
        return sessao.getUtilizadorAtual()
                .map(utilizador -> utilizador.isAtivo() && utilizador.podeApagarReservas())
                .orElse(false);
    }

    private Reserva procurarReserva(int idReserva) {
        return reservaDAO.procurarPorId(idReserva)
                .orElseThrow(() -> new IllegalArgumentException("A reserva n.º " + idReserva + " não existe."));
    }

    private static void validarDatas(LocalDate entrada, LocalDate saida) {
        if (entrada == null) {
            throw new IllegalArgumentException("Indique a data de entrada.");
        }
        if (saida == null) {
            throw new IllegalArgumentException("Indique a data de saída.");
        }
        if (!saida.isAfter(entrada)) {
            throw new IllegalArgumentException("A data de saída deve ser posterior à data de entrada.");
        }
        if (entrada.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("A data de entrada não pode ser anterior a hoje.");
        }
    }

    private void exigirRececao() {
        Permissoes.exigirPerfil(sessao, "Apenas o rececionista ou o gestor podem gerir reservas.", Perfil.RECECIONISTA, Perfil.GESTOR);
    }

    // Listagem filtrada e paginada. O histórico fica separado das reservas ativas.
    public List<Reserva> listarReservasFiltradas(boolean historico, EstadoReserva filtro, int pagina) {
        exigirRececao();
        return reservaDAO.listarPorEstados(estadosDoFiltro(historico, filtro), pagina, 10);
    }

    public int contarReservasFiltradas(boolean historico, EstadoReserva filtro) {
        exigirRececao();
        return reservaDAO.contarPorEstados(estadosDoFiltro(historico, filtro));
    }



    private List<EstadoReserva> estadosDoFiltro(boolean historico, EstadoReserva filtro) {
        if (historico) {

            if (filtro == null) {
                return List.of(EstadoReserva.CHECK_OUT, EstadoReserva.CANCELADA);
            }

            return List.of(filtro);
        }

        // Reservas ativas
        if (filtro == null) {
            return List.of(EstadoReserva.PENDENTE, EstadoReserva.CHECK_IN);
        }

        if (filtro != EstadoReserva.PENDENTE && filtro != EstadoReserva.CHECK_IN) {
            throw new IllegalArgumentException("Estado inválido para reservas ativas.");
        }

        return List.of(filtro);
    }




    // Determina os estados que aparecem no histórico.
    private List<EstadoReserva> estadosHistorico(EstadoReserva estado, boolean filtroAplicado) {
        // Sem filtro: apenas reservas terminadas.
        if (!filtroAplicado) {
            return List.of(EstadoReserva.CHECK_OUT, EstadoReserva.CANCELADA);
        }

        // Filtro "Todos": os quatro estados.
        if (estado == null) {
            return List.of(EstadoReserva.PENDENTE, EstadoReserva.CHECK_IN, EstadoReserva.CHECK_OUT, EstadoReserva.CANCELADA);
        }

        // Um estado específico.
        return List.of(estado);
    }

    // Lista as reservas do histórico com paginação.
    public List<Reserva> listarHistoricoComFiltro(EstadoReserva estado, boolean filtroAplicado, int pagina) {
        exigirRececao();
        return reservaDAO.listarPorEstados(estadosHistorico(estado, filtroAplicado), pagina, 10);
    }

    // Conta as reservas do histórico.
    public int contarHistoricoComFiltro(EstadoReserva estado, boolean filtroAplicado) {
        exigirRececao();
        return reservaDAO.contarPorEstados(estadosHistorico(estado, filtroAplicado));
    }
}
