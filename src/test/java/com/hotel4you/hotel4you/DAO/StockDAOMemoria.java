package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.StockFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link StockDAO} em memória, <b>só para testes unitários</b>. Respeita o contrato do DAO real:
 * o fornecedor é único pelo identificador, o artigo pelo nome, e a entrada guarda-se toda ou nada.
 * Com encomenda, guarda-a e atualiza o último preço e taxa de cada artigo (S5-04).
 * Regista também as saídas de stock e os consumos, tudo ou nada (S6-04).
 */
public class StockDAOMemoria implements StockDAO {

    private final Map<String, Fornecedor> fornecedores = new LinkedHashMap<>();
    private final Map<String, Artigo> artigos = new LinkedHashMap<>();
    private final List<MovimentoStock> movimentos = new ArrayList<>();
    private final List<EncomendaFornecedor> encomendas = new ArrayList<>();
    /** S9-06: quantidade de cada fornecedor (pelo identificador, em minúsculas) em cada artigo (pelo nome, em minúsculas). */
    private final Map<String, Map<String, Integer>> stockPorFornecedor = new LinkedHashMap<>();
    private int proximoIdFornecedor = 1;
    private int proximoIdArtigo = 1;

    @Override
    public void registarEntrada(Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                List<MovimentoStock> entradas) {
        if (encomenda != null && encomenda.linhas().size() != entradas.size()) {
            throw new IllegalArgumentException("Tem de haver uma entrada por cada linha da encomenda.");
        }
        Map<String, Artigo> copia = new LinkedHashMap<>();
        artigos.forEach((nome, artigo) -> copia.put(nome, copiar(artigo)));
        Fornecedor guardado = fornecedores.get(fornecedor.getIdentificador().toLowerCase());
        if (guardado == null) {
            fornecedor.setId(proximoIdFornecedor++);
            guardado = fornecedor;
        } else {
            fornecedor.setId(guardado.getId());
        }
        int idArtigo = proximoIdArtigo;
        List<Object[]> entradasPorFornecedor = new ArrayList<>();
        for (int i = 0; i < entradas.size(); i++) {
            MovimentoStock entrada = entradas.get(i);
            String chave = entrada.getArtigo().getNome().toLowerCase();
            Artigo artigo = copia.get(chave);
            if (artigo == null) {
                Artigo pedido = entrada.getArtigo();
                artigo = new Artigo(idArtigo++, pedido.getNome(), pedido.getUnidade(), 0);
                artigo.setConsumivel(pedido.isConsumivel());   // S8-05: só na criação do produto
                copia.put(chave, artigo);
            }
            artigo.aplicar(entrada);
            entrada.getArtigo().setId(artigo.getId());   // como o DAO real, o artigo recebido fica com o identificador
            entradasPorFornecedor.add(new Object[]{chave, entrada.getQuantidade()});
            artigo.setFornecedor(guardado);
            if (entrada.getArtigo().temConversaoCaixa()) {   // S7-02
                artigo.definirConversaoCaixa(entrada.getArtigo().getUnidadesPorCaixa());
            }
            if (encomenda != null) {
                LinhaEncomenda linha = encomenda.linhas().get(i);
                artigo.setUltimoPreco(linha.precoUnitario().preco().valor(),
                        linha.precoUnitario().unidade().getAbreviatura(), linha.imposto().percentagem());
            }
        }
        // Só chega aqui se nenhuma entrada falhou.
        fornecedores.putIfAbsent(guardado.getIdentificador().toLowerCase(), guardado);
        artigos.clear();
        artigos.putAll(copia);
        for (Object[] entrada : entradasPorFornecedor) {   // S9-06: a quantidade fica na linha deste fornecedor
            stockPorFornecedor.computeIfAbsent((String) entrada[0], chave -> new LinkedHashMap<>())
                    .merge(guardado.getIdentificador().toLowerCase(), (Integer) entrada[1], Integer::sum);
        }
        proximoIdArtigo = idArtigo;
        for (MovimentoStock entrada : entradas) {   // S10-02: fica registada a origem
            entrada.definirOrigem(guardado.getNome(), encomenda == null ? null : encomenda.numero());
        }
        movimentos.addAll(entradas);
        if (encomenda != null) {
            encomendas.add(encomenda);
        }
    }

    @Override
    public List<Artigo> listarArtigos() {
        // Devolve cópias, como o DAO real (cada leitura traz valores novos).
        List<Artigo> lista = new ArrayList<>();
        artigos.values().forEach(artigo -> lista.add(copiar(artigo)));
        lista.forEach(artigo -> artigo.setStockPorFornecedor(stockDe(artigo.getNome())));
        lista.sort((a, b) -> a.getNome().compareToIgnoreCase(b.getNome()));
        return lista;
    }

    @Override
    public void registarSaidas(List<MovimentoStock> saidas) {
        Map<Integer, Integer> real = new LinkedHashMap<>();
        for (Artigo artigo : artigos.values()) {
            real.put(artigo.getId(), artigo.getQuantidadeAtual());
        }
        for (MovimentoStock saida : saidas) {
            if (saida.getTipo() == TipoMovimento.ENTRADA) {
                throw new IllegalArgumentException("As entradas registam-se com registarEntrada.");
            }
            Integer atual = real.get(saida.getArtigo().getId());
            if (atual == null) {
                throw new DAOException("O artigo '" + saida.getArtigo().getNome() + "' já não existe.");
            }
            if (saida.getTipo() == TipoMovimento.SAIDA && saida.getQuantidade() > atual) {
                throw new DAOException("Stock insuficiente de '" + saida.getArtigo().getNome() + "': existem "
                        + atual + " e foram pedidos " + saida.getQuantidade() + ".");
            }
            if (saida.getTipo().alteraStock()) {   // a devolução só fica no histórico (S9-08)
                real.put(saida.getArtigo().getId(), Math.max(0, atual - saida.getQuantidade()));
            }
        }
        // Só chega aqui se nenhuma saída falhou.
        for (Artigo artigo : artigos.values()) {
            int quantidade = real.get(artigo.getId());
            if (quantidade != artigo.getQuantidadeAtual()) {
                Artigo novo = new Artigo(artigo.getId(), artigo.getNome(), artigo.getUnidade(), quantidade);
                copiarDados(artigo, novo);
                artigos.put(artigo.getNome().toLowerCase(), novo);
            }
        }
        for (MovimentoStock saida : saidas) {   // S9-06: o desconto sai primeiro do fornecedor mais antigo
            if (saida.getTipo().alteraStock()) {
                descontarFornecedores(saida.getArtigo().getNome().toLowerCase(), saida.getQuantidade());
            }
        }
        movimentos.addAll(saidas);
    }

    @Override
    public List<MovimentoStock> listarSaidas() {
        List<MovimentoStock> saidas = new ArrayList<>();
        for (MovimentoStock movimento : movimentos) {
            if (movimento.getTipo() == TipoMovimento.SAIDA || movimento.getTipo() == TipoMovimento.UTILIZACAO) {
                saidas.add(0, movimento);   // do mais recente para o mais antigo
            }
        }
        return saidas;
    }

    @Override
    public List<MovimentoStock> listarMovimentos(int idArtigo) {
        List<MovimentoStock> doArtigo = new ArrayList<>();
        for (MovimentoStock movimento : movimentos) {
            if (movimento.getArtigo().getId() == idArtigo) {
                doArtigo.add(0, movimento);   // do mais recente para o mais antigo
            }
        }
        return doArtigo;
    }

    /** O stock de um artigo por fornecedor, pela ordem em que cada fornecedor deu a primeira entrada. */
    @Override
    public List<MovimentoStock> listarEntradas(int idArtigo) {
        List<MovimentoStock> entradas = new ArrayList<>();
        for (MovimentoStock movimento : movimentos) {
            if (movimento.getArtigo().getId() == idArtigo && movimento.getTipo() == TipoMovimento.ENTRADA) {
                entradas.add(movimento);
            }
        }
        return entradas;
    }

    @Override
    public List<MovimentoStock> listarSaidas(int idArtigo) {
        List<MovimentoStock> saidas = new ArrayList<>();
        for (MovimentoStock movimento : listarSaidas()) {
            if (movimento.getArtigo().getId() == idArtigo) {
                saidas.add(movimento);
            }
        }
        return saidas;
    }

    private List<StockFornecedor> stockDe(String nomeArtigo) {
        List<StockFornecedor> lista = new ArrayList<>();
        Map<String, Integer> quantidades = stockPorFornecedor.getOrDefault(nomeArtigo.toLowerCase(), Map.of());
        quantidades.forEach((identificador, quantidade) ->
                lista.add(new StockFornecedor(fornecedores.get(identificador), quantidade, null, null, null)));
        return lista;
    }

    private void descontarFornecedores(String chaveArtigo, int quantidade) {
        int porDescontar = quantidade;
        Map<String, Integer> quantidades = stockPorFornecedor.getOrDefault(chaveArtigo, new LinkedHashMap<>());
        for (Map.Entry<String, Integer> fornecedor : quantidades.entrySet()) {
            int descontar = Math.min(porDescontar, fornecedor.getValue());
            fornecedor.setValue(fornecedor.getValue() - descontar);
            porDescontar -= descontar;
        }
    }

    @Override
    public void definirConsumivel(int idArtigo, boolean consumivel) {
        for (Artigo artigo : artigos.values()) {
            if (artigo.getId() == idArtigo) {
                artigo.setConsumivel(consumivel);
                return;
            }
        }
        throw new DAOException("O artigo com id " + idArtigo + " não existe.");
    }

    /** @return os movimentos guardados, pela ordem de registo (para os testes confirmarem) */
    public List<MovimentoStock> getMovimentos() {
        return List.copyOf(movimentos);
    }

    /** @return as encomendas guardadas, pela ordem de entrada (para os testes confirmarem) */
    public List<EncomendaFornecedor> getEncomendas() {
        return List.copyOf(encomendas);
    }

    /**
     * Indica quanto do artigo está usado em reservas (o DAO real calcula-o a partir de dbo.ReservaProduto).
     *
     * @param nome       nome do artigo
     * @param quantidade quantidade usada em reservas não canceladas
     */
    public void definirReservado(String nome, int quantidade) {
        artigos.get(nome.toLowerCase()).setQuantidadeReservada(quantidade);
    }

    @Override
    public void guardarConversaoCaixa(int idArtigo, int unidadesPorCaixa, boolean converterCaixas) {
        Artigo artigo = artigos.values().stream().filter(a -> a.getId() == idArtigo).findFirst()
                .orElseThrow(() -> new DAOException("O artigo com id " + idArtigo + " não existe."));
        if (converterCaixas) {
            if (!artigo.estaEmCaixas()) {
                throw new DAOException("O artigo com id " + idArtigo + " já não está em caixas.");
            }
            artigo.converterCaixasParaUnidades(unidadesPorCaixa);
        } else {
            artigo.definirConversaoCaixa(unidadesPorCaixa);
        }
    }

    /**
     * Junta um artigo diretamente ao stock (para os testes de produtos antigos, ainda em caixas).
     *
     * @param artigo artigo a guardar; recebe um identificador novo
     */
    public void guardarArtigo(Artigo artigo) {
        artigo.setId(proximoIdArtigo++);
        artigos.put(artigo.getNome().toLowerCase(), artigo);
    }

    /** @return os fornecedores guardados (para os testes confirmarem) */
    public List<Fornecedor> getFornecedores() {
        return new ArrayList<>(fornecedores.values());
    }

    private static Artigo copiar(Artigo original) {
        Artigo copia = new Artigo(original.getId(), original.getNome(), original.getUnidade(),
                original.getQuantidadeAtual());
        copiarDados(original, copia);
        return copia;
    }

    private static void copiarDados(Artigo original, Artigo copia) {
        copia.setFornecedor(original.getFornecedor());
        copia.setQuantidadeReservada(original.getQuantidadeReservada());
        copia.setConsumivel(original.isConsumivel());
        if (original.temConversaoCaixa()) {
            copia.definirConversaoCaixa(original.getUnidadesPorCaixa());
        }
        copia.setUltimoPreco(original.getPrecoUnitario(), original.getUnidadePreco(), original.getTaxaPercentagem());
    }
}
