package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.ImportacaoDAO;
import com.hotel4you.hotel4you.DAO.StockDAO;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.ConversaoUnidades;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.ProdutoCoincidente;
import com.hotel4you.hotel4you.Model.StockFornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Entrada de stock a partir do XML do fornecedor (S4-03 e S4-04) e consulta do stock.
 * <p>
 * Só o rececionista (funcionário) e o gestor podem usar este controller. O XML é sempre validado
 * contra o XSD antes de ser lido (ver {@link LeitorEncomendaXml}); um XML inválido nunca chega a
 * gerar entradas. A entrada regista, por cada linha da encomenda, o artigo (descrição do produto),
 * a quantidade, o fornecedor e a data/hora do registo, e é guardada por inteiro ou não é guardada.
 * <p>
 * S5-04 (stock completo): cada linha guarda também as caixas e unidades, o preço unitário, a taxa e o total
 * da linha, e cada encomenda guarda o total das linhas, o total das taxas e o total com taxas. Os valores
 * são calculados por {@link EncomendaFornecedor#totais()} e {@link LinhaEncomenda}, não copiados do XML.
 * <p>
 * S6-04: saída de stock com justificação (avarias, perdas), histórico de saídas e indicação dos
 * produtos consumíveis. A regra do stock (não fica negativo, a justificação é obrigatória) está no
 * model ({@link Artigo#aplicar(MovimentoStock)} e {@link MovimentoStock}).
 * <p>
 * S7-02: o stock fica sempre na unidade principal de cada produto. Uma linha em caixas é convertida com
 * a conversão do ficheiro ou, se não vier, com a que o gestor ou o funcionário define
 * ({@link #darEntrada(EncomendaFornecedor, Map)}); a regra está em {@link ConversaoUnidades}. A conversão
 * de cada produto também se define em "Unidades dos produtos" ({@link #definirConversaoCaixa(int, int)}).
 * <p>
 * S9-06: quando dois fornecedores enviam o mesmo artigo, o produto existente nunca é apagado nem substituído.
 * {@link #consultarProdutosCoincidentes(EncomendaFornecedor)} diz que produtos do ficheiro têm o nome de um
 * produto que só vem de outros fornecedores; quem aprova decide se é o mesmo produto (o produto mestre fica com a
 * quantidade de cada fornecedor) ou um produto diferente (fica à parte, com o nome do fornecedor).
 * <p>
 * S9-08: {@link #consultarMovimentos(Integer)} devolve o histórico de movimentos de um produto.
 */
public class GestaoStockController {

    /** Limites das colunas: dbo.Artigo (Nome, Unidade) e dbo.Fornecedor (Nome, Nif). */
    private static final int MAX_NOME = 100;
    private static final int MAX_UNIDADE = 20;
    private static final int MAX_IDENTIFICADOR_FORNECEDOR = 20;

    private final StockDAO stockDAO;
    private final Sessao sessao;

    /**
     * @param stockDAO onde o stock, os artigos e os fornecedores são guardados
     * @param sessao   sessão com o utilizador autenticado
     */
    public GestaoStockController(StockDAO stockDAO, Sessao sessao) {
        this.stockDAO = Objects.requireNonNull(stockDAO);
        this.sessao = Objects.requireNonNull(sessao);
    }

    /**
     * Dá entrada em stock do material de uma encomenda já validada. Cada linha soma a sua quantidade
     * ao artigo com a mesma descrição (que é criado se ainda não existir) e fica registada como um
     * movimento de entrada, feito pelo utilizador autenticado.
     *
     * @param encomenda encomenda lida de um XML válido (a que o fornecedor enviou e o hotel aprovou)
     * @return o número de linhas que deram entrada
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão conhecida (S7-02); nada é guardado
     * @throws IllegalArgumentException se alguma linha for inválida (quantidade a zero, textos longos
     *                                  demais ou unidade diferente da do artigo já em stock); nada é guardado
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public int darEntrada(EncomendaFornecedor encomenda) {
        return darEntrada(encomenda, Map.of());
    }

    /**
     * Igual a {@link #darEntrada(EncomendaFornecedor)}, com as conversões definidas pelo gestor ou pelo
     * funcionário para os produtos cujo ficheiro não as traz (S7-02).
     *
     * @param encomenda  encomenda lida de um ficheiro válido
     * @param conversoes unidades por caixa de cada produto, pela descrição do produto (maiúsculas e
     *                   minúsculas não contam); a conversão do ficheiro tem prioridade
     * @return o número de linhas que deram entrada
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão conhecida; nada é guardado
     * @throws IllegalArgumentException se alguma linha for inválida; nada é guardado
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public int darEntrada(EncomendaFornecedor encomenda, Map<String, Integer> conversoes) {
        return darEntrada(encomenda, conversoes, Map.of());
    }

    /**
     * Igual a {@link #darEntrada(EncomendaFornecedor, Map)}, com a indicação de que produtos novos são
     * consumíveis (S8-05). A indicação só conta na <b>criação</b> do produto: um produto que já existe em
     * stock mantém a que tem (troca-se em "Consumível sim/não", na consulta do stock).
     *
     * @param encomenda   encomenda lida de um ficheiro válido
     * @param conversoes  unidades por caixa de cada produto, pela descrição do produto
     * @param consumiveis para cada produto novo, pela descrição (maiúsculas e minúsculas não contam),
     *                    {@code true} se é consumível; sem indicação o produto novo fica como não consumível
     * @return o número de linhas que deram entrada
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão conhecida; nada é guardado
     * @throws IllegalArgumentException se alguma linha for inválida; nada é guardado
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public int darEntrada(EncomendaFornecedor encomenda, Map<String, Integer> conversoes,
                          Map<String, Boolean> consumiveis) {
        return darEntrada(encomenda, conversoes, consumiveis, Map.of());
    }

    /**
     * Igual a {@link #darEntrada(EncomendaFornecedor, Map, Map)}, com a decisão sobre os produtos que têm o nome
     * de um produto que já existe de outros fornecedores (S9-06, ver {@link #consultarProdutosCoincidentes}).
     *
     * @param encomenda    encomenda lida de um ficheiro válido
     * @param conversoes   unidades por caixa de cada produto, pela descrição do produto
     * @param consumiveis  para cada produto novo, pela descrição, {@code true} se é consumível
     * @param mesmoProduto para cada produto coincidente, pela descrição, {@code true} se é o mesmo produto (a
     *                     quantidade soma ao produto mestre, na linha deste fornecedor) ou {@code false} se é um
     *                     produto diferente (é criado à parte, com o nome do fornecedor). Sem decisão, é o mesmo produto.
     * @return o número de linhas que deram entrada
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão conhecida; nada é guardado
     * @throws IllegalArgumentException se alguma linha for inválida; nada é guardado
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public int darEntrada(EncomendaFornecedor encomenda, Map<String, Integer> conversoes,
                          Map<String, Boolean> consumiveis, Map<String, Boolean> mesmoProduto) {
        return darEntrada(encomenda, conversoes, consumiveis, mesmoProduto, null, null);
    }

    /**
     * Igual a {@link #darEntrada(EncomendaFornecedor, Map, Map, Map)}, para um ficheiro importado: a entrada em
     * stock e a aprovação do ficheiro ficam gravadas na mesma transação (S9-04). Se o ficheiro já tiver
     * sido aprovado ou rejeitado por outro utilizador, nada é gravado.
     *
     * @param encomenda     encomenda lida do ficheiro
     * @param conversoes    unidades por caixa de cada produto, pela descrição do produto
     * @param consumiveis   para cada produto novo, se é consumível
     * @param mesmoProduto  para cada produto coincidente, se é o mesmo produto (S9-06)
     * @param aprovada      o ficheiro, já aprovado no model; {@code null} se a entrada não vier de um ficheiro
     * @param importacaoDAO onde a aprovação é guardada (usado só pelos DAO sem transações)
     * @return o número de linhas que deram entrada
     * @throws AcessoDadosException se não for possível guardar; nada fica gravado
     */
    public int darEntrada(EncomendaFornecedor encomenda, Map<String, Integer> conversoes,
                          Map<String, Boolean> consumiveis, Map<String, Boolean> mesmoProduto,
                          ImportacaoFornecedor aprovada, ImportacaoDAO importacaoDAO) {
        exigirStock();
        Objects.requireNonNull(encomenda, "A encomenda é obrigatória.");
        encomenda.validarValores();
        Fornecedor fornecedor = criarFornecedor(encomenda.fornecedor());
        List<MovimentoStock> entradas = criarEntradas(fornecedor, encomenda.linhas(), chavesPorNome(conversoes),
                chavesPorNome(consumiveis), chavesPorNome(mesmoProduto));
        try {
            if (aprovada == null) {
                stockDAO.registarEntrada(fornecedor, encomenda, entradas);
            } else {
                stockDAO.registarEntradaAprovada(fornecedor, encomenda, entradas, aprovada, importacaoDAO);
            }
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
        return entradas.size();
    }

    /**
     * Os produtos de uma encomenda que ainda não existem em stock e vão ser criados quando ela der entrada
     * (S8-05), para quem aprova indicar se cada um é consumível.
     *
     * @param encomenda encomenda lida de um ficheiro válido
     * @return as descrições dos produtos novos, pela ordem do ficheiro e sem repetições
     * @throws SecurityException    se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException se não for possível ler o stock
     */
    public List<String> consultarProdutosNovos(EncomendaFornecedor encomenda) {
        return consultarProdutosNovos(encomenda, Map.of());
    }

    /**
     * Igual a {@link #consultarProdutosNovos(EncomendaFornecedor)}, tendo em conta a decisão sobre os produtos
     * coincidentes (S9-06): um produto que se decidiu ser diferente vai ser criado à parte, por isso também precisa
     * da indicação de consumível.
     *
     * @param encomenda    encomenda lida de um ficheiro válido
     * @param mesmoProduto para cada produto coincidente, pela descrição, {@code true} se é o mesmo produto
     * @return as descrições (as do ficheiro) dos produtos que vão ser criados, pela ordem do ficheiro e sem repetições
     * @throws SecurityException    se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException se não for possível ler o stock
     */
    public List<String> consultarProdutosNovos(EncomendaFornecedor encomenda, Map<String, Boolean> mesmoProduto) {
        exigirStock();
        Objects.requireNonNull(encomenda, "A encomenda é obrigatória.");
        Fornecedor fornecedor = criarFornecedor(encomenda.fornecedor());
        Map<String, Boolean> decisoes = chavesPorNome(mesmoProduto);
        Map<String, Artigo> emStock = artigosEmStock();
        Map<String, String> novos = new LinkedHashMap<>();
        for (LinhaEncomenda linha : encomenda.linhas()) {
            String chave = chave(linha.descricao());
            String chaveEfetiva = chave(nomeEfetivo(linha.descricao(), fornecedor, emStock.get(chave), decisoes.get(chave)));
            if (!emStock.containsKey(chaveEfetiva)) {
                novos.putIfAbsent(chave, linha.descricao().trim());
            }
        }
        return List.copyOf(novos.values());
    }

    /**
     * Os produtos de uma encomenda que têm o mesmo nome de um produto que já está em stock, mas só de outros
     * fornecedores (S9-06). Nada é apagado nem substituído: quem aprova o ficheiro decide, para cada um, se é o
     * mesmo produto (produto mestre) ou um produto diferente.
     *
     * @param encomenda encomenda lida de um ficheiro válido
     * @return os produtos coincidentes, pela ordem do ficheiro e sem repetições (vazio se não há nenhum)
     * @throws SecurityException    se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException se não for possível ler o stock
     */
    public List<ProdutoCoincidente> consultarProdutosCoincidentes(EncomendaFornecedor encomenda) {
        exigirStock();
        Objects.requireNonNull(encomenda, "A encomenda é obrigatória.");
        String fornecedor = encomenda.fornecedor().identificador();
        Map<String, Artigo> emStock = artigosEmStock();
        Map<String, ProdutoCoincidente> coincidentes = new LinkedHashMap<>();
        for (LinhaEncomenda linha : encomenda.linhas()) {
            String chave = chave(linha.descricao());
            Artigo existente = emStock.get(chave);
            if (existente != null && !coincidentes.containsKey(chave) && soDeOutrosFornecedores(existente, fornecedor)) {
                List<String> nomes = new ArrayList<>();
                for (StockFornecedor stock : existente.getStockPorFornecedor()) {
                    nomes.add(stock.fornecedor().getNome());
                }
                coincidentes.put(chave, new ProdutoCoincidente(linha.descricao().trim(), nomes));
            }
        }
        return List.copyOf(coincidentes.values());
    }

    /**
     * Histórico de movimentos de um produto (S9-08): entradas, saídas, consumos e devoluções, do mais recente para
     * o mais antigo, cada um com a data, a quantidade e a reserva ou o quarto.
     *
     * @param idArtigo identificador do produto; {@code null} (nenhum produto selecionado) dá sempre uma lista vazia
     * @return os movimentos só desse produto
     * @throws IllegalArgumentException se o produto não existir
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível ler
     */
    public List<MovimentoStock> consultarMovimentos(Integer idArtigo) {
        exigirStock();
        if (idArtigo == null) {
            return List.of();
        }
        procurarArtigo(idArtigo);
        try {
            return stockDAO.listarMovimentos(idArtigo);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Totais do produto mestre (S10-02): entradas por fornecedor, total das entradas e total das saídas.
     *
     * @param idArtigo identificador do produto mestre
     * @return o texto a mostrar por cima do histórico
     */
    public String resumoHistorico(int idArtigo) {
        exigirStock();
        procurarArtigo(idArtigo);
        try {
            List<MovimentoStock> entradas = stockDAO.listarEntradas(idArtigo);
            List<MovimentoStock> saidas = stockDAO.listarSaidas(idArtigo);
            String texto = "Entradas:";
            Map<String, Integer> porFornecedor = MovimentoStock.somarPorFornecedor(entradas);
            for (String fornecedor : porFornecedor.keySet()) {
                texto += " " + fornecedor + " " + porFornecedor.get(fornecedor) + ";";
            }
            texto += " total " + MovimentoStock.somarQuantidades(entradas);
            texto += " | Saídas e consumos: " + MovimentoStock.somarQuantidades(saidas);
            return texto;
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Consulta o stock atual de todos os artigos.
     *
     * @return os artigos com a quantidade em stock e o fornecedor, ordenados por nome
     * @throws SecurityException    se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException se não for possível ler
     */
    public List<Artigo> consultarStock() {
        exigirStock();
        try {
            return stockDAO.listarArtigos();
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Dá saída de stock de um produto (S6-04): desconta a quantidade ao stock real e regista o movimento
     * com a justificação, o utilizador autenticado e a data/hora.
     *
     * @param idArtigo     identificador do produto
     * @param quantidade   quantidade a retirar, pelo menos 1
     * @param justificacao motivo da saída (ex.: "Televisão avariada no quarto 205"), obrigatório
     * @return o movimento de saída registado
     * @throws IllegalArgumentException se o produto não existir, a quantidade for inferior a 1, a
     *                                  justificação estiver vazia ou o stock real não chegar
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public MovimentoStock darSaida(int idArtigo, int quantidade, String justificacao) {
        exigirStock();
        Artigo artigo = procurarArtigo(idArtigo);
        MovimentoStock saida = new MovimentoStock(TipoMovimento.SAIDA, quantidade, LocalDateTime.now(),
                utilizadorAtual(), artigo, justificacao);
        try {
            artigo.aplicar(saida);   // regra do model: o stock real não pode ficar negativo
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        try {
            stockDAO.registarSaidas(List.of(saida));
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
        return saida;
    }

    /**
     * @return o histórico de saídas de stock e de consumos no check-out, do mais recente para o mais antigo
     * @throws SecurityException    se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException se não for possível ler
     */
    public List<MovimentoStock> consultarHistoricoSaidas() {
        exigirStock();
        try {
            return stockDAO.listarSaidas();
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Indica se um produto é consumível (gasta-se com o uso e no check-out não volta ao stock).
     *
     * @param idArtigo   identificador do produto
     * @param consumivel {@code true} se for consumível
     * @throws IllegalArgumentException se o produto não existir
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void definirConsumivel(int idArtigo, boolean consumivel) {
        exigirStock();
        procurarArtigo(idArtigo);
        try {
            stockDAO.definirConsumivel(idArtigo, consumivel);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /** Lê o produto agora (com o stock real e o que está em uso). */
    /**
     * Define quantas unidades tem uma caixa de um produto (S7-02). Se o produto ainda estiver guardado em
     * caixas (importado antes da S7-02), o stock, os quartos, as reservas e o histórico passam a contar
     * unidades (ex.: 5 cx com 1 cx = 10 un passam a 50 un).
     *
     * @param idArtigo         produto do stock
     * @param unidadesPorCaixa unidades numa caixa (pelo menos 1)
     * @return o produto já com a conversão
     * @throws IllegalArgumentException se o produto não existir ou a conversão for inválida
     * @throws SecurityException        se o utilizador não for rececionista nem gestor
     * @throws AcessoDadosException     se não for possível guardar
     */
    public Artigo definirConversaoCaixa(int idArtigo, int unidadesPorCaixa) {
        exigirStock();
        Artigo artigo = procurarArtigo(idArtigo);
        boolean converter = artigo.estaEmCaixas();
        if (converter) {
            artigo.converterCaixasParaUnidades(unidadesPorCaixa);
        } else {
            artigo.definirConversaoCaixa(unidadesPorCaixa);
        }
        try {
            stockDAO.guardarConversaoCaixa(idArtigo, unidadesPorCaixa, converter);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
        return artigo;
    }

    private Artigo procurarArtigo(int idArtigo) {
        for (Artigo artigo : consultarStock()) {
            if (artigo.getId() == idArtigo) {
                return artigo;
            }
        }
        throw new IllegalArgumentException("Escolha um produto que exista em stock.");
    }

    private static Fornecedor criarFornecedor(FornecedorEncomenda dados) {
        limitar(dados.identificador(), MAX_IDENTIFICADOR_FORNECEDOR, "O identificador do fornecedor");
        limitar(dados.nome(), MAX_NOME, "O nome do fornecedor");
        return new Fornecedor(0, dados.nome(), dados.identificador(), "");
    }

    /**
     * Uma entrada por linha, já na unidade principal do produto (S7-02). A conversão de caixas vem do
     * ficheiro, das conversões definidas agora ou da que o produto já tem (ver {@link ConversaoUnidades}).
     */
    private List<MovimentoStock> criarEntradas(Fornecedor fornecedor, List<LinhaEncomenda> linhas,
                                               Map<String, Integer> conversoes, Map<String, Boolean> consumiveis,
                                               Map<String, Boolean> mesmoProduto) {
        Map<String, Artigo> emStock = artigosEmStock();
        Map<String, String> unidades = new HashMap<>();
        emStock.forEach((chave, artigo) -> unidades.put(chave, artigo.getUnidade()));
        LocalDateTime agora = LocalDateTime.now();
        List<MovimentoStock> entradas = new ArrayList<>();
        for (LinhaEncomenda linha : linhas) {
            String nome = linha.descricao();
            String chave = chave(nome);
            String prefixo = "Linha " + linha.numero() + ": ";
            if (linha.quantidade().valor() < 1) {
                throw new IllegalArgumentException(prefixo + "a quantidade tem de ser pelo menos 1.");
            }
            limitar(nome, MAX_NOME, prefixo + "a descrição do produto");
            // S9-06: se for decidido que é um produto diferente, é outro produto (com o nome do fornecedor).
            String nomeProduto = nomeEfetivo(nome, fornecedor, emStock.get(chave), mesmoProduto.get(chave));
            String chaveProduto = chave(nomeProduto);
            limitar(nomeProduto, MAX_NOME, prefixo + "a descrição do produto com o nome do fornecedor");
            Artigo existente = emStock.get(chaveProduto);
            Integer conversao = ConversaoUnidades.escolherConversao(linha, conversoes.get(chave),
                    existente == null ? null : existente.getUnidadesPorCaixa());
            String unidade = ConversaoUnidades.unidadePrincipal(linha);
            int quantidade = ConversaoUnidades.quantidadeNaUnidadePrincipal(linha, conversao);
            limitar(unidade, MAX_UNIDADE, prefixo + "a unidade");
            exigirMesmaUnidade(unidades, chaveProduto, unidade, prefixo + "'" + nomeProduto.trim() + "'");
            Artigo pedido = new Artigo(0, nomeProduto, unidade, 0);
            pedido.setConsumivel(existente == null && Boolean.TRUE.equals(consumiveis.get(chave)));   // S8-05
            if (conversao != null) {
                pedido.definirConversaoCaixa(conversao);
            }
            entradas.add(new MovimentoStock(TipoMovimento.ENTRADA, quantidade, agora, utilizadorAtual(), pedido));
        }
        return entradas;
    }

    /**
     * O nome com que o produto da linha dá entrada (S9-06): o da linha, ou, se o produto coincide com o de outros
     * fornecedores e se decidiu que é um produto diferente, o da linha com o nome do fornecedor.
     */
    private static String nomeEfetivo(String descricao, Fornecedor fornecedor, Artigo existente, Boolean mesmoProduto) {
        boolean diferente = Boolean.FALSE.equals(mesmoProduto) && existente != null
                && soDeOutrosFornecedores(existente, fornecedor.getIdentificador());
        return diferente ? descricao.trim() + " (" + fornecedor.getNome().trim() + ")" : descricao;
    }

    /** {@code true} se o produto já tem stock de fornecedores e nenhum é o do identificador indicado. */
    private static boolean soDeOutrosFornecedores(Artigo artigo, String identificadorFornecedor) {
        if (artigo.getStockPorFornecedor().isEmpty()) {
            return false;
        }
        for (StockFornecedor stock : artigo.getStockPorFornecedor()) {
            if (stock.fornecedor().getIdentificador().trim().equalsIgnoreCase(identificadorFornecedor.trim())) {
                return false;
            }
        }
        return true;
    }

    /** Não se somam unidades diferentes no mesmo produto (nem com um produto antigo ainda em caixas). */
    private static void exigirMesmaUnidade(Map<String, String> unidades, String chave, String unidade,
                                           String descricao) {
        String existente = unidades.putIfAbsent(chave, unidade);
        if (existente == null || existente.equals(unidade)) {
            return;
        }
        if (Artigo.CAIXA.equalsIgnoreCase(existente)) {
            throw new IllegalArgumentException(descricao + " ainda está em stock em caixas. Defina quantas "
                    + "unidades tem uma caixa em \"Unidades dos produtos\" e aprove de novo.");
        }
        throw new IllegalArgumentException(descricao + " está em stock em '" + existente
                + "' e o ficheiro indica '" + unidade + "'. Não se somam unidades diferentes.");
    }

    /** Cada artigo já em stock, pelo nome em minúsculas. */
    private Map<String, Artigo> artigosEmStock() {
        Map<String, Artigo> artigos = new HashMap<>();
        for (Artigo artigo : consultarStock()) {
            artigos.put(chave(artigo.getNome()), artigo);
        }
        return artigos;
    }

    /** As indicações do utilizador (conversões, consumíveis), com os nomes na mesma forma que {@link #chave(String)}. */
    private static <V> Map<String, V> chavesPorNome(Map<String, V> indicacoes) {
        Map<String, V> porChave = new HashMap<>();
        if (indicacoes != null) {
            indicacoes.forEach((nome, valor) -> porChave.put(chave(nome), valor));
        }
        return porChave;
    }

    private static String chave(String nome) {
        return nome.trim().toLowerCase(Locale.ROOT);
    }

    private Utilizador utilizadorAtual() {
        return sessao.getUtilizadorAtual().orElseThrow(() -> new SecurityException("Inicie sessão."));
    }

    private static void limitar(String texto, int maximo, String descricao) {
        if (texto != null && texto.trim().length() > maximo) {
            throw new IllegalArgumentException(descricao + " não pode ter mais de " + maximo + " caracteres.");
        }
    }

    private void exigirStock() {
        Permissoes.exigirPerfil(sessao, "Apenas o rececionista ou o gestor podem gerir o stock.",
                Perfil.RECECIONISTA, Perfil.GESTOR);
    }
}
