package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.PassagemDAO;
import com.hotel4you.hotel4you.DAO.ServicoDAO;
import com.hotel4you.hotel4you.DAO.StockDAO;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import com.hotel4you.hotel4you.Utils.Constantes;
import com.hotel4you.hotel4you.Utils.Utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Configuração dos serviços do hotel e dos extras de quarto (S4-05).
 * <p>
 * O gestor cria, edita (incluindo o preço) e desativa serviços e extras, sem mexer na base de dados.
 * O rececionista só os consulta (e só vê os ativos). Cada item é cobrado por unidade ou por noite
 * (S5-09). Os serviços juntos a uma reserva são somados ao preço do alojamento no total
 * ({@link com.hotel4you.hotel4you.Model.Reserva#calcularTotal()}) com o valor que tinham quando a
 * reserva foi criada: alterar o preço aqui só se aplica às reservas seguintes.
 * <p>
 * S7-01: o gestor pode ligar um serviço a um produto do stock (ex.: o extra "Água 50cl" gasta 1 garrafa
 * de água). Nas reservas, esse produto dá baixa no stock no check-in.
 * <p>
 * Cada <b>serviço</b> (não os extras) fica sempre ligado a um local da picagem de cartões, sem o gestor fazer nada:
 * ao criar ou atualizar um serviço, se ainda não tiver local, usa-se o local que já existir com o nome do serviço
 * ou cria-se um novo com esse nome. Quem tiver o serviço na reserva pode picar o cartão nesse local
 * ({@link com.hotel4you.hotel4you.Model.PoliticaAcesso}) e as picagens ficam registadas nele. Os locais também
 * se configuram em {@link GestaoLocaisController}.
 */
public class GestaoServicosController {

    /** Tamanhos máximos das colunas de {@code dbo.Servico} e valor máximo de DECIMAL(10,2). */
    private static final int MAX_NOME = 80;
    private static final int MAX_CATEGORIA = 40;
    private static final int MAX_NOME_LOCAL = 60;
    /** Piso do local que se cria sozinho para um serviço (o gestor pode mudá-lo em Configurar locais). */
    private static final int PISO_LOCAL_AUTOMATICO = 1;
    private static final int MAX_DESCRICAO = 200;
    private static final BigDecimal PRECO_MAXIMO = new BigDecimal("99999999.99");

    private final ServicoDAO servicoDAO;
    /** Produtos do stock que podem ser ligados a um serviço (S7-01); {@code null} se não forem usados. */
    private final StockDAO stockDAO;
    /** Locais do hotel que podem ser ligados a um serviço; {@code null} se não forem usados. */
    private final PassagemDAO passagemDAO;
    private final Sessao sessao;

    /**
     * @param servicoDAO onde os serviços e extras são guardados
     * @param sessao     sessão com o utilizador autenticado
     */
    public GestaoServicosController(ServicoDAO servicoDAO, Sessao sessao) {
        this(servicoDAO, null, sessao);
    }

    /**
     * @param servicoDAO onde os serviços e extras são guardados
     * @param stockDAO   stock do hotel, para ligar serviços a produtos (S7-01)
     * @param sessao     sessão com o utilizador autenticado
     */
    public GestaoServicosController(ServicoDAO servicoDAO, StockDAO stockDAO, Sessao sessao) {
        this(servicoDAO, stockDAO, null, sessao);
    }

    /**
     * @param servicoDAO  onde os serviços e extras são guardados
     * @param stockDAO    stock do hotel, para ligar serviços a produtos (S7-01)
     * @param passagemDAO locais do hotel, para ligar serviços a locais de picagem
     * @param sessao      sessão com o utilizador autenticado
     */
    public GestaoServicosController(ServicoDAO servicoDAO, StockDAO stockDAO, PassagemDAO passagemDAO, Sessao sessao) {
        this.servicoDAO = Objects.requireNonNull(servicoDAO);
        this.stockDAO = stockDAO;
        this.passagemDAO = passagemDAO;
        this.sessao = Objects.requireNonNull(sessao);
    }

    /**
     * @return os locais do hotel a que um serviço se pode ligar, sem o quarto (vazio se os locais não forem usados)
     * @throws SecurityException se o utilizador não for gestor
     */
    public List<LocalHotel> consultarLocais() {
        exigirGestor();
        return passagemDAO == null
                ? List.of()
                : passagemDAO.listarLocais().stream().filter(local -> !local.isQuarto()).toList();
    }

    /**
     * @return os produtos do stock que podem ser ligados a um serviço (vazio se o stock não for usado)
     * @throws SecurityException se o utilizador não for gestor
     */
    public List<Artigo> consultarProdutosStock() {
        exigirGestor();
        return stockDAO == null ? List.of() : stockDAO.listarArtigos();
    }

    /**
     * @return {@code true} se o utilizador atual pode criar, editar e desativar (só o gestor)
     */
    public boolean podeConfigurar() {
        return Permissoes.temPerfil(sessao, Perfil.GESTOR);
    }

    /**
     * Consulta os serviços e extras. O gestor vê todos (incluindo os desativados); o rececionista
     * só vê os ativos.
     *
     * @return os serviços e extras, agrupados por tipo e categoria
     * @throws SecurityException se o utilizador não for rececionista nem gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível ler
     */
    public List<Servico> consultarServicos() {
        Permissoes.exigirPerfil(sessao, "Apenas o rececionista ou o gestor podem consultar os serviços e extras.",
                Perfil.RECECIONISTA, Perfil.GESTOR);
        return podeConfigurar() ? servicoDAO.listarTodos() : servicoDAO.listarAtivos();
    }

    /**
     * Cria um serviço ou extra novo, ativo.
     *
     * @param tipo      serviço do hotel ou extra de quarto
     * @param nome      nome (obrigatório, sem repetir)
     * @param categoria categoria (ex.: "Spa", "Bebidas"); pode ser vazia
     * @param descricao descrição; pode ser vazia
     * @param valor     preço acrescentado ao cliente, não negativo
     * @param cobranca  forma de cobrança: por unidade ou por noite
     * @return o item guardado, já com identificador
     * @throws IllegalArgumentException se algum dado for inválido ou o nome já existir
     * @throws SecurityException        se o utilizador não for gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public Servico criarServico(TipoServico tipo, String nome, String categoria, String descricao,
                                BigDecimal valor, TipoCobranca cobranca) {
        return criarServico(tipo, nome, categoria, descricao, valor, cobranca, null, 0);
    }

    /**
     * Igual a {@link #criarServico(TipoServico, String, String, String, BigDecimal, TipoCobranca)}, com o
     * produto do stock que o serviço gasta (S7-01).
     *
     * @param idProduto         produto do stock ligado ao serviço, ou {@code null} se não usar stock
     * @param quantidadeProduto quantidade do produto por cada unidade do serviço (pelo menos 1 se houver produto)
     * @throws IllegalArgumentException também se o produto não existir em stock ou a quantidade for inválida
     */
    public Servico criarServico(TipoServico tipo, String nome, String categoria, String descricao,
                                BigDecimal valor, TipoCobranca cobranca, Integer idProduto, int quantidadeProduto) {
        return criarServico(tipo, nome, categoria, descricao, valor, cobranca, idProduto, quantidadeProduto, null);
    }

    /**
     * Igual a {@link #criarServico(TipoServico, String, String, String, BigDecimal, TipoCobranca, Integer, int)},
     * com o local do hotel a que o serviço dá acesso na picagem de cartões.
     *
     * @param codigoLocal código do local ligado ao serviço (ex.: {@code CAMPO_DE_PADEL}); se for {@code null}, um
     *                    serviço usa o local com o seu nome (que se cria se ainda não existir)
     * @throws IllegalArgumentException também se o local não existir ou for o quarto
     */
    public Servico criarServico(TipoServico tipo, String nome, String categoria, String descricao,
                                BigDecimal valor, TipoCobranca cobranca, Integer idProduto, int quantidadeProduto,
                                String codigoLocal) {
        return criarServico(tipo, nome, categoria, descricao, valor, cobranca, idProduto, quantidadeProduto,
                codigoLocal, null);
    }

    /**
     * Igual a {@link #criarServico(TipoServico, String, String, String, BigDecimal, TipoCobranca, Integer, int, String)},
     * mas o serviço pode criar o seu próprio local: se não houver {@code codigoLocal} e for indicado
     * {@code pisoLocalNovo}, cria-se (ou reaproveita-se) um local com o nome do serviço, que passa a aparecer na
     * janela de picagem de cartões e só abre a quem tiver o serviço na reserva.
     *
     * @param pisoLocalNovo piso do local novo (-1 a 3), ou {@code null} para o piso por omissão
     * @throws IllegalArgumentException também se o piso ou o nome do serviço não servirem para um local
     */
    public Servico criarServico(TipoServico tipo, String nome, String categoria, String descricao,
                                BigDecimal valor, TipoCobranca cobranca, Integer idProduto, int quantidadeProduto,
                                String codigoLocal, Integer pisoLocalNovo) {
        exigirGestor();
        BigDecimal preco = validar(tipo, nome, categoria, descricao, valor, cobranca);
        exigirNomeLivre(nome, 0);
        Servico servico = new Servico(0, tipo, nome, categoria, descricao, preco, cobranca, true);
        ligarProduto(servico, idProduto, quantidadeProduto);
        ligarOuCriarLocal(servico, nome, codigoLocal, pisoLocalNovo);
        garantirLocalDoServico(servico);
        return servicoDAO.inserir(servico);
    }

    /**
     * Edita um serviço ou extra (incluindo o preço) ou desativa-o. O preço novo só se aplica às
     * reservas criadas a partir daqui.
     *
     * @param id        identificador do item
     * @param tipo      serviço do hotel ou extra de quarto
     * @param nome      nome (obrigatório, sem repetir)
     * @param categoria categoria; pode ser vazia
     * @param descricao descrição; pode ser vazia
     * @param valor     preço acrescentado ao cliente, não negativo
     * @param cobranca  forma de cobrança: por unidade ou por noite
     * @param ativo     {@code false} para desativar o item
     * @throws IllegalArgumentException se o item não existir, algum dado for inválido ou o nome já existir noutro item
     * @throws SecurityException        se o utilizador não for gestor
     * @throws com.hotel4you.hotel4you.DAO.DAOException se não for possível guardar
     */
    public void editarServico(int id, TipoServico tipo, String nome, String categoria, String descricao,
                              BigDecimal valor, TipoCobranca cobranca, boolean ativo) {
        editar(id, tipo, nome, categoria, descricao, valor, cobranca, ativo, false, null, 0, false, null, null);
    }

    /**
     * Igual a {@link #editarServico(int, TipoServico, String, String, String, BigDecimal, TipoCobranca, boolean)},
     * com o produto do stock que o serviço gasta (S7-01). Mudar o produto só se aplica às reservas que
     * ainda não fizeram check-in.
     *
     * @param idProduto         produto do stock ligado ao serviço, ou {@code null} para deixar de usar stock
     * @param quantidadeProduto quantidade do produto por cada unidade do serviço (pelo menos 1 se houver produto)
     * @throws IllegalArgumentException também se o produto não existir em stock ou a quantidade for inválida
     */
    public void editarServico(int id, TipoServico tipo, String nome, String categoria, String descricao,
                              BigDecimal valor, TipoCobranca cobranca, boolean ativo,
                              Integer idProduto, int quantidadeProduto) {
        editar(id, tipo, nome, categoria, descricao, valor, cobranca, ativo, true, idProduto, quantidadeProduto,
                false, null, null);
    }

    /**
     * Igual a {@link #editarServico(int, TipoServico, String, String, String, BigDecimal, TipoCobranca, boolean, Integer, int)},
     * com o local do hotel a que o serviço dá acesso na picagem de cartões. Mudar o local só se aplica às picagens
     * seguintes; as passagens já registadas mantêm o local onde foram feitas.
     *
     * @param codigoLocal código do local ligado ao serviço; se for {@code null}, um serviço usa o local com o seu
     *                    nome (que se cria se ainda não existir)
     * @throws IllegalArgumentException também se o local não existir ou for o quarto
     */
    public void editarServico(int id, TipoServico tipo, String nome, String categoria, String descricao,
                              BigDecimal valor, TipoCobranca cobranca, boolean ativo,
                              Integer idProduto, int quantidadeProduto, String codigoLocal) {
        editar(id, tipo, nome, categoria, descricao, valor, cobranca, ativo, true, idProduto, quantidadeProduto,
                true, codigoLocal, null);
    }

    /**
     * Igual a {@link #editarServico(int, TipoServico, String, String, String, BigDecimal, TipoCobranca, boolean, Integer, int, String)},
     * mas, se não houver {@code codigoLocal} e for indicado {@code pisoLocalNovo}, cria (ou reaproveita) um local
     * com o nome do serviço e liga-o ao serviço.
     *
     * @param pisoLocalNovo piso do local novo (-1 a 3), ou {@code null} para o piso por omissão
     */
    public void editarServico(int id, TipoServico tipo, String nome, String categoria, String descricao,
                              BigDecimal valor, TipoCobranca cobranca, boolean ativo,
                              Integer idProduto, int quantidadeProduto, String codigoLocal, Integer pisoLocalNovo) {
        editar(id, tipo, nome, categoria, descricao, valor, cobranca, ativo, true, idProduto, quantidadeProduto,
                true, codigoLocal, pisoLocalNovo);
    }

    private void editar(int id, TipoServico tipo, String nome, String categoria, String descricao,
                        BigDecimal valor, TipoCobranca cobranca, boolean ativo,
                        boolean mudaProduto, Integer idProduto, int quantidadeProduto,
                        boolean mudaLocal, String codigoLocal, Integer pisoLocalNovo) {
        exigirGestor();
        Servico servico = servicoDAO.procurarPorId(id)
                .orElseThrow(() -> new IllegalArgumentException("O serviço ou extra selecionado não existe."));
        BigDecimal preco = validar(tipo, nome, categoria, descricao, valor, cobranca);
        exigirNomeLivre(nome, id);
        if (mudaProduto) {
            ligarProduto(servico, idProduto, quantidadeProduto);
        }
        servico.setTipo(tipo);
        if (mudaLocal) {
            ligarOuCriarLocal(servico, nome, codigoLocal, pisoLocalNovo);
        }

        servico.setNome(nome);
        servico.setCategoria(categoria);
        servico.setDescricao(descricao);
        servico.setValor(preco);
        servico.setCobranca(cobranca);
        servico.setAtivo(ativo);
        garantirLocalDoServico(servico);
        servicoDAO.atualizar(servico);
    }

    private BigDecimal validar(TipoServico tipo, String nome, String categoria, String descricao,
                               BigDecimal valor, TipoCobranca cobranca) {
        if (tipo == null) {
            throw new IllegalArgumentException("Escolha o tipo: serviço ou extra de quarto.");
        }
        if (cobranca == null) {
            throw new IllegalArgumentException("Escolha a forma de cobrança: por unidade ou por noite.");
        }
        if (!Utils.estaPreenchido(nome)) {
            throw new IllegalArgumentException("Introduza o nome do serviço ou extra.");
        }
        if (nome.trim().length() > MAX_NOME) {
            throw new IllegalArgumentException("O nome não pode ter mais de " + MAX_NOME + " caracteres.");
        }
        if (categoria != null && categoria.trim().length() > MAX_CATEGORIA) {
            throw new IllegalArgumentException("A categoria não pode ter mais de " + MAX_CATEGORIA + " caracteres.");
        }
        if (descricao != null && descricao.trim().length() > MAX_DESCRICAO) {
            throw new IllegalArgumentException("A descrição não pode ter mais de " + MAX_DESCRICAO + " caracteres.");
        }
        if (valor == null) {
            throw new IllegalArgumentException("Introduza o preço.");
        }
        if (valor.signum() < 0) {
            throw new IllegalArgumentException("O preço não pode ser negativo.");
        }
        BigDecimal preco = valor.setScale(2, RoundingMode.HALF_UP);
        if (preco.compareTo(PRECO_MAXIMO) > 0) {
            throw new IllegalArgumentException("O preço não pode ser superior a "
                    + PRECO_MAXIMO.toPlainString().replace('.', ',') + ".");
        }
        return preco;
    }

    /** Liga o serviço ao produto escolhido (lido agora do stock) ou desliga-o se não houver produto. */
    private void ligarProduto(Servico servico, Integer idProduto, int quantidade) {
        if (idProduto == null) {
            servico.desligarProduto();
            return;
        }
        if (stockDAO == null) {
            throw new IllegalStateException("O stock não está disponível neste ecrã.");
        }
        Artigo produto = stockDAO.procurarArtigo(idProduto)
                .orElseThrow(() -> new IllegalArgumentException("Escolha um produto que exista em stock."));
        produto.exigirUnidadePrincipal();   // S7-02: a quantidade por unidade do serviço é na unidade principal
        servico.ligarProduto(produto, quantidade);
    }

    /**
     * Liga o serviço ao local escolhido; se não houver local escolhido mas houver piso para um local novo, cria o
     * local com o nome do serviço (ou reaproveita o que já tiver esse código); senão desliga o serviço de locais.
     */
    private void ligarOuCriarLocal(Servico servico, String nomeServico, String codigoLocal, Integer pisoLocalNovo) {
        if (servico.getTipo() == TipoServico.EXTRA) {
            servico.desligarLocal();
            return;
        }
        boolean semLocalEscolhido = codigoLocal == null || codigoLocal.isBlank();
        if (!semLocalEscolhido || pisoLocalNovo == null) {
            ligarLocal(servico, codigoLocal);
            return;
        }
        if (passagemDAO == null) {
            throw new IllegalStateException("Os locais não estão disponíveis neste ecrã.");
        }
        String codigo = LocalHotel.gerarCodigo(nomeServico);
        if (codigo.isEmpty()) {
            throw new IllegalArgumentException("O nome do serviço tem de ter letras ou números para criar o local.");
        }
        if (nomeServico.trim().length() > MAX_NOME_LOCAL) {
            throw new IllegalArgumentException("O nome do serviço é demasiado grande para ser também o nome de um "
                    + "local (máximo " + MAX_NOME_LOCAL + " caracteres). Escolha um local já existente.");
        }
        if (!Constantes.pisoValido(pisoLocalNovo)) {
            throw new IllegalArgumentException("Escolha o piso do local (de " + Constantes.PISO_MIN
                    + " a " + Constantes.PISO_MAX + ").");
        }
        LocalHotel local = passagemDAO.procurarLocal(codigo).orElseGet(() -> passagemDAO.inserirLocal(
                new LocalHotel(0, codigo, nomeServico.trim(), pisoLocalNovo, true)));
        servico.ligarLocal(local);   // recusa o quarto
    }

    /**
     * Um serviço (não um extra) sem local passa a ter um: o que já existir com o nome do serviço ou, se não
     * houver, um novo com esse nome, que aparece logo na picagem de cartões. Não faz nada se os locais não forem
     * usados ou se o nome não der um código válido.
     */
    private void garantirLocalDoServico(Servico servico) {
        if (servico.getTipo() == TipoServico.EXTRA) {
            servico.desligarLocal();
            return;
        }
        if (passagemDAO == null || servico.temLocal()) {
            return;
        }
        String codigo = LocalHotel.gerarCodigo(servico.getNome());
        if (codigo.isEmpty()) {
            return;
        }
        String nomeLocal = servico.getNome().trim();
        if (nomeLocal.length() > MAX_NOME_LOCAL) {
            nomeLocal = nomeLocal.substring(0, MAX_NOME_LOCAL).trim();
        }
        String nome = nomeLocal;
        LocalHotel local = passagemDAO.procurarLocal(codigo).orElseGet(() -> passagemDAO.inserirLocal(
                new LocalHotel(0, codigo, nome, PISO_LOCAL_AUTOMATICO, true)));
        servico.ligarLocal(local);
    }

    /** Liga o serviço ao local escolhido (lido agora da base de dados) ou desliga-o se não houver local. */
    private void ligarLocal(Servico servico, String codigoLocal) {
        if (codigoLocal == null || codigoLocal.isBlank()) {
            servico.desligarLocal();
            return;
        }
        if (passagemDAO == null) {
            throw new IllegalStateException("Os locais não estão disponíveis neste ecrã.");
        }
        LocalHotel local = passagemDAO.procurarLocal(codigoLocal.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new IllegalArgumentException("Escolha um local que exista."));
        servico.ligarLocal(local);   // recusa o quarto
    }

    private void exigirNomeLivre(String nome, int idIgnorado) {
        boolean emUso = servicoDAO.listarTodos().stream()
                .anyMatch(s -> s.getId() != idIgnorado && s.getNome().equalsIgnoreCase(nome.trim()));
        if (emUso) {
            throw new IllegalArgumentException("Já existe um serviço ou extra com o nome '" + nome.trim() + "'.");
        }
    }

    private void exigirGestor() {
        Permissoes.exigirPerfil(sessao, "Apenas o gestor pode configurar os serviços e extras.", Perfil.GESTOR);
    }
}