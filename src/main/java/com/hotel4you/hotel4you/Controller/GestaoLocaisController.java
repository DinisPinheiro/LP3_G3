package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.PassagemDAO;
import com.hotel4you.hotel4you.DAO.ServicoDAO;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.Constantes;
import com.hotel4you.hotel4you.Utils.Utils;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Configuração dos locais do hotel onde se pica o cartão (ex.: o campo de padel).
 * <p>
 * O gestor cria, edita e remove locais sem mexer na base de dados. Um local novo aparece logo na janela de
 * picagem e na consulta de passagens por local. Para um cliente poder entrar nele, o gestor liga o local a um
 * serviço em "Serviços e extras" ({@link GestaoServicosController}): o cartão só abre o local se a reserva tiver
 * esse serviço ({@link com.hotel4you.hotel4you.Model.PoliticaAcesso#paraCliente}).
 * <p>
 * O código de um local é gerado a partir do nome quando se cria e não se altera depois, porque as passagens
 * registadas o guardam. Os 8 locais base do hotel podem ser renomeados, mas não removidos. Só o gestor configura.
 */
public class GestaoLocaisController {

    /** Tamanho máximo do nome (coluna {@code Nome} de {@code dbo.LocalHotel}). */
    private static final int MAX_NOME = 60;

    /** Locais que o script SQL cria e que o resto da aplicação conhece pelo código. */
    private static final Set<String> LOCAIS_BASE = Set.of(
            LocalHotel.QUARTO, LocalHotel.RESTAURANTE, LocalHotel.PISCINA, LocalHotel.COZINHA,
            LocalHotel.RECECAO, LocalHotel.BAR, LocalHotel.CONFERENCIAS, LocalHotel.ARMAZEM);

    private final PassagemDAO passagemDAO;
    private final ServicoDAO servicoDAO;
    private final Sessao sessao;

    /**
     * @param passagemDAO onde os locais são guardados
     * @param servicoDAO  serviços, para saber que serviços estão ligados a cada local
     * @param sessao      sessão com o utilizador autenticado
     */
    public GestaoLocaisController(PassagemDAO passagemDAO, ServicoDAO servicoDAO, Sessao sessao) {
        this.passagemDAO = Objects.requireNonNull(passagemDAO);
        this.servicoDAO = Objects.requireNonNull(servicoDAO);
        this.sessao = Objects.requireNonNull(sessao);
    }

    /**
     * @return todos os locais do hotel, pela ordem em que foram criados
     * @throws SecurityException se o utilizador não for gestor
     */
    public List<LocalHotel> consultarLocais() {
        exigirGestor();
        return passagemDAO.listarLocais();
    }

    /**
     * @param codigo código do local
     * @return {@code true} se é um dos locais base do hotel (não pode ser removido)
     */
    public boolean isLocalBase(String codigo) {
        return codigo != null && LOCAIS_BASE.contains(codigo.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * @param codigo código do local
     * @return os serviços e extras ligados a este local
     * @throws SecurityException se o utilizador não for gestor
     */
    public List<Servico> consultarServicosDoLocal(String codigo) {
        exigirGestor();
        String procurado = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        return servicoDAO.listarTodos().stream()
                .filter(s -> s.temLocal() && s.getLocal().getCodigo().equals(procurado))
                .toList();
    }

    /**
     * Cria um local novo. O código é gerado a partir do nome (ex.: "Campo de padel" dá {@code CAMPO_DE_PADEL}).
     *
     * @param nome         nome do local (obrigatório, sem repetir)
     * @param piso         piso do local (-1 a 3)
     * @param exigeServico {@code true} se o cartão do cliente só abre o local com um serviço ligado a ele na reserva
     * @return o local guardado, já com identificador
     * @throws IllegalArgumentException se o nome ou o piso forem inválidos ou o local já existir
     * @throws SecurityException        se o utilizador não for gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public LocalHotel criarLocal(String nome, Integer piso, boolean exigeServico) {
        exigirGestor();
        validarNome(nome);
        validarPiso(piso);
        String codigo = LocalHotel.gerarCodigo(nome);
        if (codigo.isEmpty()) {
            throw new IllegalArgumentException("O nome do local tem de ter letras ou números.");
        }
        if (codigo.length() > LocalHotel.MAX_CODIGO) {
            throw new IllegalArgumentException("O nome do local é demasiado grande.");
        }
        exigirNomeELivre(nome, null);
        return passagemDAO.inserirLocal(new LocalHotel(0, codigo, nome.trim(), piso, exigeServico));
    }

    /**
     * Edita o nome, o piso e a exigência de serviço de um local. O código mantém-se.
     *
     * @param codigo       código do local a editar
     * @param nome         nome novo (obrigatório, sem repetir)
     * @param piso         piso novo (-1 a 3); ignorado no quarto, que não tem piso próprio
     * @param exigeServico {@code true} se o cartão do cliente só abre o local com um serviço ligado a ele
     * @throws IllegalArgumentException se o local não existir ou algum dado for inválido
     * @throws SecurityException        se o utilizador não for gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public void editarLocal(String codigo, String nome, Integer piso, boolean exigeServico) {
        exigirGestor();
        LocalHotel atual = procurar(codigo);
        validarNome(nome);
        if (!atual.isQuarto()) {
            validarPiso(piso);
        }
        exigirNomeELivre(nome, atual.getCodigo());
        passagemDAO.atualizarLocal(new LocalHotel(atual.getId(), atual.getCodigo(), nome.trim(),
                atual.isQuarto() ? null : piso, exigeServico));
    }

    /**
     * Remove um local criado pelo gestor que nunca foi usado: sem passagens e sem serviços ligados.
     *
     * @param codigo código do local
     * @throws IllegalArgumentException se o local não existir, for um local base ou tiver serviços ligados
     * @throws SecurityException        se o utilizador não for gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se o local já tiver passagens ou não for possível remover
     */
    public void removerLocal(String codigo) {
        exigirGestor();
        LocalHotel local = procurar(codigo);
        if (isLocalBase(local.getCodigo())) {
            throw new IllegalArgumentException("Os locais base do hotel não podem ser removidos.");
        }
        List<Servico> ligados = consultarServicosDoLocal(local.getCodigo());
        if (!ligados.isEmpty()) {
            throw new IllegalArgumentException("Há serviços ligados a este local (" + ligados.get(0).getNome()
                    + (ligados.size() > 1 ? " e mais " + (ligados.size() - 1) : "")
                    + "). Mude o local desses serviços antes de o remover.");
        }
        passagemDAO.removerLocal(local.getCodigo());
    }

    private LocalHotel procurar(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("Escolha um local.");
        }
        return passagemDAO.procurarLocal(codigo.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("O local selecionado não existe."));
    }

    private static void validarNome(String nome) {
        if (!Utils.estaPreenchido(nome)) {
            throw new IllegalArgumentException("Introduza o nome do local.");
        }
        if (nome.trim().length() > MAX_NOME) {
            throw new IllegalArgumentException("O nome não pode ter mais de " + MAX_NOME + " caracteres.");
        }
    }

    private static void validarPiso(Integer piso) {
        if (piso == null || !Constantes.pisoValido(piso)) {
            throw new IllegalArgumentException("Escolha o piso do local (de " + Constantes.PISO_MIN
                    + " a " + Constantes.PISO_MAX + ").");
        }
    }

    /**
     * O nome e o código gerado a partir dele não podem coincidir com os de outro local.
     *
     * @param codigoProprio código do local que se está a editar (não conta como "outro"); {@code null} ao criar
     */
    private void exigirNomeELivre(String nome, String codigoProprio) {
        String codigoDoNome = LocalHotel.gerarCodigo(nome);
        for (LocalHotel outro : passagemDAO.listarLocais()) {
            if (outro.getCodigo().equals(codigoProprio)) {
                continue;
            }
            if (outro.getNome().equalsIgnoreCase(nome.trim()) || outro.getCodigo().equals(codigoDoNome)) {
                throw new IllegalArgumentException("Já existe um local com o nome '" + nome.trim() + "'.");
            }
        }
    }

    private void exigirGestor() {
        Permissoes.exigirPerfil(sessao, "Apenas o gestor pode configurar os locais.", Perfil.GESTOR);
    }
}
