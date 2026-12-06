package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ClienteDAO;
import com.hotel4you.hotel4you.DAO.ReservaDAO;
import com.hotel4you.hotel4you.DAO.SugestaoQueixaDAO;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Sugestões e queixas dos clientes (S8-02).
 * <ul>
 *   <li>o rececionista (e o gestor) regista uma sugestão ou queixa de um cliente, e da reserva se existir;</li>
 *   <li>só o gestor consulta, filtra por tipo e estado, coloca em análise e marca como tratada.</li>
 * </ul>
 * Verifica as permissões e vai buscar os dados; as regras (o que é válido, que estados se podem mudar)
 * estão no model, em {@link SugestaoQueixa}.
 */
public class SugestoesQueixasController {

    /** Clientes mostrados de cada vez na pesquisa do ecrã de registo. */
    static final int CLIENTES_NA_PESQUISA = 20;

    private final SugestaoQueixaDAO sugestaoDAO;
    private final ClienteDAO clienteDAO;
    private final ReservaDAO reservaDAO;
    private final Sessao sessao;

    /**
     * @param sugestaoDAO onde ficam as sugestões e queixas
     * @param clienteDAO  para escolher o cliente
     * @param reservaDAO  para escolher a reserva do cliente
     * @param sessao      sessão com o utilizador autenticado
     */
    public SugestoesQueixasController(SugestaoQueixaDAO sugestaoDAO, ClienteDAO clienteDAO, ReservaDAO reservaDAO,
                                      Sessao sessao) {
        this.sugestaoDAO = Objects.requireNonNull(sugestaoDAO);
        this.clienteDAO = Objects.requireNonNull(clienteDAO);
        this.reservaDAO = Objects.requireNonNull(reservaDAO);
        this.sessao = Objects.requireNonNull(sessao);
    }

    // ---- registo (rececionista e gestor) -------------------------------------------------------------

    /**
     * Regista uma sugestão ou queixa nova, aberta.
     *
     * @param tipo      sugestão ou queixa
     * @param idCliente cliente que a fez
     * @param idReserva reserva do cliente a que se refere, ou {@code null}
     * @param descricao o que o cliente disse
     * @return a sugestão ou queixa guardada, já com id
     * @throws IllegalArgumentException se algum dado for inválido, o cliente ou a reserva não existirem ou a
     *                                  reserva for de outro cliente
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public SugestaoQueixa registar(TipoSugestao tipo, Integer idCliente, Integer idReserva, String descricao) {
        Utilizador quem = exigirRececao();
        if (idCliente == null) {
            throw new IllegalArgumentException("Escolha o cliente.");
        }
        Cliente cliente = clienteDAO.procurarPorId(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("O cliente escolhido não existe."));
        Reserva reserva = idReserva == null ? null : reservaDAO.procurarPorId(idReserva)
                .orElseThrow(() -> new IllegalArgumentException("A reserva n.º " + idReserva + " não existe."));
        SugestaoQueixa nova = SugestaoQueixa.registar(tipo, cliente, reserva, descricao, quem, LocalDateTime.now());
        return sugestaoDAO.inserir(nova);
    }

    /**
     * Procura clientes pelo nome ou pelo NIF, para escolher no registo.
     *
     * @param texto parte do nome ou do NIF; vazio mostra os primeiros
     * @return até {@value #CLIENTES_NA_PESQUISA} clientes
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     */
    public List<Cliente> pesquisarClientes(String texto) {
        exigirRececao();
        return clienteDAO.lerPagina(texto == null ? "" : texto.trim(), 0, CLIENTES_NA_PESQUISA).itens();
    }

    /**
     * @param idCliente cliente escolhido
     * @return as reservas desse cliente, para associar a sugestão ou queixa (opcional)
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     */
    public List<Reserva> reservasDoCliente(int idCliente) {
        exigirRececao();
        return reservaDAO.listarPorCliente(idCliente);
    }

    // ---- consulta e tratamento (gestor) --------------------------------------------------------------

    /**
     * Lista as sugestões e queixas, das mais recentes para as mais antigas.
     *
     * @param tipo   tipo a mostrar, ou {@code null} para todos
     * @param estado estado a mostrar, ou {@code null} para todos
     * @return as que correspondem aos filtros
     * @throws SecurityException se o utilizador não for gestor
     */
    public List<SugestaoQueixa> consultar(TipoSugestao tipo, EstadoSugestao estado) {
        exigirGestor();
        return sugestaoDAO.listar(tipo, estado);
    }

    /**
     * O gestor começa a tratar de uma sugestão ou queixa aberta.
     *
     * @param id identificador
     * @return a sugestão ou queixa atualizada
     * @throws IllegalArgumentException se não existir ou não estiver aberta
     * @throws SecurityException        se o utilizador não for gestor
     */
    public SugestaoQueixa colocarEmAnalise(int id) {
        exigirGestor();
        SugestaoQueixa sugestao = procurar(id);
        try {
            sugestao.colocarEmAnalise();
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        sugestaoDAO.atualizarEstado(sugestao);
        return sugestao;
    }

    /**
     * Marca uma sugestão ou queixa como tratada (fica com a data e o gestor que a tratou).
     *
     * @param id identificador
     * @return a sugestão ou queixa atualizada
     * @throws IllegalArgumentException se não existir ou já estiver tratada
     * @throws SecurityException        se o utilizador não for gestor
     */
    public SugestaoQueixa marcarComoTratada(int id) {
        Utilizador gestor = exigirGestor();
        SugestaoQueixa sugestao = procurar(id);
        try {
            sugestao.marcarComoTratada(gestor, LocalDateTime.now());
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        sugestaoDAO.atualizarEstado(sugestao);
        return sugestao;
    }

    /** @return {@code true} se o utilizador pode consultar e tratar (gestor) */
    public boolean podeConsultar() {
        return Permissoes.temPerfil(sessao, Perfil.GESTOR);
    }

    private SugestaoQueixa procurar(int id) {
        return sugestaoDAO.procurarPorId(id)
                .orElseThrow(() -> new IllegalArgumentException("A sugestão ou queixa escolhida não existe."));
    }

    private Utilizador exigirRececao() {
        Permissoes.exigirPerfil(sessao, "Apenas o rececionista ou o gestor podem registar sugestões e queixas.",
                Perfil.RECECIONISTA, Perfil.GESTOR);
        return utilizadorAtual();
    }

    private Utilizador exigirGestor() {
        Permissoes.exigirPerfil(sessao, "Apenas o gestor pode consultar e tratar as sugestões e queixas.",
                Perfil.GESTOR);
        return utilizadorAtual();
    }

    private Utilizador utilizadorAtual() {
        return sessao.getUtilizadorAtual().orElseThrow(() -> new SecurityException("Inicie sessão."));
    }
}
