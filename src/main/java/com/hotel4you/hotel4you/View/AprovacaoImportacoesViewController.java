package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.AprovacaoImportacoesController;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.ConversaoEmFaltaException;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.ProdutoCoincidente;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.enums.EstadoImportacao;
import com.hotel4you.hotel4you.Model.encomenda.TotaisEncomenda;
import com.hotel4you.hotel4you.Utils.ErroXml;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.Utils.Utils;
import com.hotel4you.hotel4you.Utils.XmlInvalidoException;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.GridPane;
import javafx.stage.FileChooser;

import java.io.File;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * ViewController do ecrã em que o gestor ou o rececionista aprova ou rejeita os ficheiros enviados
 * pelos fornecedores ({@code AprovacaoImportacoesView.fxml}, S5-03).
 * <p>
 * Mostra a lista de ficheiros pendentes, aprovados ou rejeitados e, ao selecionar um, o seu conteúdo.
 * As regras (só um ficheiro pendente pode ser decidido, só os aprovados dão entrada em stock) estão
 * no {@link AprovacaoImportacoesController}.
 * <p>
 * S7-05: a lista, o conteúdo do ficheiro, a aprovação e a rejeição correm em segundo plano, para o ecrã
 * não bloquear numa rede lenta.
 */
public class AprovacaoImportacoesViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";
    private static final String COR_NEUTRA = "-fx-text-fill: #555555;";
    private static final String OPCAO_MESMO = "Mesmo produto";
    private static final String OPCAO_DIFERENTE = "Produto diferente";
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Opção do filtro: um estado, ou todos os estados quando o estado é {@code null}. */
    private record Filtro(String texto, EstadoImportacao estado) {
        @Override
        public String toString() {
            return texto;
        }
    }

    private final AprovacaoImportacoesController controller;

    @FXML
    private ComboBox<Filtro> comboFiltro;
    @FXML
    private Label labelMensagem;
    @FXML
    private TableView<ImportacaoFornecedor> tabelaImportacoes;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaFornecedor;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaFicheiro;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaFormato;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaEncomenda;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaEnviadoEm;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaEstado;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaAviso;
    @FXML
    private TableColumn<ImportacaoFornecedor, String> colunaDecididoEm;
    @FXML
    private Label labelCabecalho;
    @FXML
    private TableView<LinhaEncomenda> tabelaLinhas;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaNumero;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaCodigo;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaDescricao;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaQuantidade;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaCaixas;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaUnidades;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaPreco;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaTaxa;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaSemTaxa;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaValorTaxa;
    @FXML
    private TableColumn<LinhaEncomenda, String> colunaTotalLinha;
    @FXML
    private Label labelTotais;
    @FXML
    private TextArea areaErros;
    @FXML
    private Button botaoAprovar;
    @FXML
    private Button botaoRejeitar;
    @FXML
    private Button botaoDescarregar;

    /**
     * @param controller controller que lista, aprova e rejeita os ficheiros
     */
    public AprovacaoImportacoesViewController(AprovacaoImportacoesController controller) {
        this.controller = controller;
    }

    /** Número do último ficheiro pedido para mostrar; respostas mais antigas são ignoradas (S7-05). */
    private int ultimoDetalhe = 0;

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        colunaFornecedor.setCellValueFactory(c -> texto(c.getValue().getFornecedor().getNome()));
        colunaFicheiro.setCellValueFactory(c -> texto(c.getValue().getNomeFicheiro()));
        colunaFormato.setCellValueFactory(c -> texto(c.getValue().getFormato().getNome()));
        colunaEncomenda.setCellValueFactory(c -> texto(c.getValue().getNumeroEncomenda()));
        colunaEnviadoEm.setCellValueFactory(c -> texto(c.getValue().getDataImportacao().format(FORMATO_DATA_HORA)));
        colunaEstado.setCellValueFactory(c -> texto(c.getValue().getEstado().getNome()));
        colunaAviso.setCellValueFactory(c -> texto(c.getValue().temDataFutura() ? "Data futura" : ""));
        colunaDecididoEm.setCellValueFactory(c -> texto(c.getValue().getDataDecisao() == null
                ? "" : c.getValue().getDataDecisao().format(FORMATO_DATA_HORA)));
        tabelaImportacoes.setPlaceholder(new Label("Não há ficheiros neste estado."));

        colunaNumero.setCellValueFactory(c -> texto(String.valueOf(c.getValue().numero())));
        colunaCodigo.setCellValueFactory(c -> texto(c.getValue().codigoProduto()));
        colunaDescricao.setCellValueFactory(c -> texto(c.getValue().descricao()));
        colunaQuantidade.setCellValueFactory(c -> texto(c.getValue().quantidade().valor()
                + " " + c.getValue().quantidade().unidade().getAbreviatura()));
        colunaCaixas.setCellValueFactory(c -> texto(c.getValue().caixas().isPresent()
                ? String.valueOf(c.getValue().caixas().getAsInt()) : ""));
        colunaUnidades.setCellValueFactory(c -> texto(c.getValue().unidades().isPresent()
                ? String.valueOf(c.getValue().unidades().getAsInt()) : ""));
        colunaPreco.setCellValueFactory(c -> texto(dinheiro(c.getValue().precoUnitario().preco().valor(), c.getValue())
                + " / " + c.getValue().precoUnitario().unidade().getAbreviatura()));
        colunaTaxa.setCellValueFactory(c -> texto(c.getValue().imposto().percentagem() + "%"));
        colunaSemTaxa.setCellValueFactory(c -> texto(dinheiro(c.getValue().subtotalCalculado(), c.getValue())));
        colunaValorTaxa.setCellValueFactory(c -> texto(dinheiro(c.getValue().taxaCalculada(), c.getValue())));
        colunaTotalLinha.setCellValueFactory(c -> texto(dinheiro(c.getValue().totalCalculado(), c.getValue())));
        tabelaLinhas.setPlaceholder(new Label("Selecione um ficheiro para ver o seu conteúdo."));

        Filtro pendentes = new Filtro("Pendentes", EstadoImportacao.PENDENTE);
        comboFiltro.setItems(FXCollections.observableArrayList(pendentes,
                new Filtro("Aprovados", EstadoImportacao.APROVADO),
                new Filtro("Rejeitados", EstadoImportacao.REJEITADO),
                new Filtro("Todos", null)));
        comboFiltro.setValue(pendentes);
        comboFiltro.setOnAction(evento -> onAtualizar());

        tabelaImportacoes.getSelectionModel().selectedItemProperty()
                .addListener((observado, anterior, selecionada) -> mostrarSelecionada(selecionada));
        onAtualizar();
    }

    /** Chamado pelo botão "Atualizar", ao mudar o filtro e ao abrir o ecrã. */
    @FXML
    private void onAtualizar() {
        atualizar(() -> { });
    }

    /** Lê a lista em segundo plano, mostra-a e depois corre {@code depois}. */
    private void atualizar(Runnable depois) {
        EstadoImportacao estado = comboFiltro.getValue().estado();
        SegundoPlano.executar("Ficheiros dos fornecedores", () -> controller.listar(estado),
                importacoes -> {
                    tabelaImportacoes.setItems(FXCollections.observableArrayList(importacoes));
                    limparDetalhe();
                    depois.run();
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Aprovar (dá entrada em stock)". */
    @FXML
    private void onAprovar() {
        ImportacaoFornecedor selecionada = tabelaImportacoes.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            return;
        }
        // S9-06: primeiro vê-se que produtos têm o nome de um produto que já existe de outros fornecedores.
        SegundoPlano.executar("Produtos coincidentes do ficheiro",
                () -> controller.consultarProdutosCoincidentes(selecionada.getId()),
                coincidentes -> {
                    Map<String, Boolean> mesmoProduto = new HashMap<>();
                    if (!coincidentes.isEmpty()) {
                        Optional<Map<String, Boolean>> decisoes = pedirMesmoProduto(coincidentes);
                        if (decisoes.isEmpty()) {
                            mostrar("Aprovação cancelada: o ficheiro continua pendente.", COR_NEUTRA);
                            return;
                        }
                        mesmoProduto.putAll(decisoes.get());
                    }
                    pedirConsumiveisEAprovar(selecionada, mesmoProduto);
                },
                this::mostrarErroDeLeitura);
    }

    /** S8-05: os produtos que vão ser criados precisam de indicação de consumível; lê-se primeiro quais são. */
    private void pedirConsumiveisEAprovar(ImportacaoFornecedor selecionada, Map<String, Boolean> mesmoProduto) {
        Map<String, Boolean> decisoes = Map.copyOf(mesmoProduto);
        SegundoPlano.executar("Produtos novos do ficheiro",
                () -> controller.consultarProdutosNovos(selecionada.getId(), decisoes),
                novos -> {
                    Map<String, Boolean> consumiveis = new HashMap<>();
                    if (!novos.isEmpty()) {
                        Optional<Map<String, Boolean>> indicados = pedirConsumiveis(novos);
                        if (indicados.isEmpty()) {
                            mostrar("Aprovação cancelada: o ficheiro continua pendente.", COR_NEUTRA);
                            return;
                        }
                        consumiveis.putAll(indicados.get());
                    }
                    aprovar(selecionada, new HashMap<>(), consumiveis, decisoes);
                },
                this::mostrarErroDeLeitura);
    }

    private void mostrarErroDeLeitura(Throwable erro) {
        if (erro instanceof XmlInvalidoException invalido) {
            mostrarErros(invalido);
        } else {
            mostrar(erro.getMessage(), COR_ERRO);
        }
    }

    /**
     * Tenta aprovar em segundo plano. Se faltar a conversão de caixas de um produto, pergunta-a e tenta
     * de novo com a resposta (S7-02).
     */
    private void aprovar(ImportacaoFornecedor selecionada, Map<String, Integer> conversoes,
                         Map<String, Boolean> consumiveis, Map<String, Boolean> mesmoProduto) {
        Map<String, Integer> copia = Map.copyOf(conversoes);
        Map<String, Boolean> indicados = Map.copyOf(consumiveis);
        Map<String, Boolean> decisoes = Map.copyOf(mesmoProduto);
        SegundoPlano.gravar(labelMensagem, "Aprovar ficheiro do fornecedor",
                () -> {
                    controller.aprovar(selecionada.getId(), copia, indicados, decisoes);
                    return null;
                },
                semResultado -> atualizar(() -> mostrar("Ficheiro aprovado: o material da encomenda "
                        + selecionada.getNumeroEncomenda() + " deu entrada em stock.", COR_SUCESSO)),
                erro -> {
                    if (erro instanceof ConversaoEmFaltaException falta) {
                        // S7-02: o ficheiro não diz quantas unidades tem uma caixa; o utilizador define-a.
                        Optional<Integer> conversao = pedirConversao(falta);
                        if (conversao.isEmpty()) {
                            mostrar("O ficheiro continua pendente: indique um número inteiro entre 1 e "
                                    + Artigo.MAX_UNIDADES_POR_CAIXA + ". " + falta.getMessage(), COR_ERRO);
                            return;
                        }
                        conversoes.put(falta.getProduto(), conversao.get());
                        aprovar(selecionada, conversoes, consumiveis, mesmoProduto);
                    } else if (erro instanceof XmlInvalidoException invalido) {
                        mostrarErros(invalido);
                    } else {
                        mostrar(erro.getMessage(), COR_ERRO);
                    }
                });
    }

    /**
     * Pergunta, para cada produto que coincide com o de outros fornecedores, se é o mesmo produto ou um produto
     * diferente (S9-06). Nada é apagado nem substituído: "Mesmo produto" soma a quantidade ao produto que já existe,
     * na linha deste fornecedor; "Produto diferente" cria um produto à parte. É preciso escolher em todos.
     *
     * @param produtos produtos do ficheiro que coincidem com produtos de outros fornecedores
     * @return a resposta de cada produto ({@code true} se é o mesmo), ou vazio se o utilizador cancelar
     */
    private Optional<Map<String, Boolean>> pedirMesmoProduto(List<ProdutoCoincidente> produtos) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Produtos que já existem");
        dialogo.setHeaderText("Estes produtos têm o mesmo nome de produtos que já estão em stock, de outros "
                + "fornecedores. Indique se é o mesmo produto (a quantidade soma ao produto que já existe e o stock "
                + "mostra a quantidade de cada fornecedor) ou um produto diferente (fica um produto à parte).");
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grelha = new GridPane();
        grelha.setHgap(12);
        grelha.setVgap(8);
        grelha.setPadding(new Insets(12, 8, 4, 8));
        Map<String, ComboBox<String>> escolhas = new LinkedHashMap<>();
        for (int i = 0; i < produtos.size(); i++) {
            ProdutoCoincidente produto = produtos.get(i);
            ComboBox<String> escolha = new ComboBox<>(FXCollections.observableArrayList(OPCAO_MESMO, OPCAO_DIFERENTE));
            escolha.setPromptText("Mesmo produto?");
            escolhas.put(produto.descricao(), escolha);
            grelha.add(new Label(produto.descricao() + " (já existe de: "
                    + String.join(", ", produto.fornecedoresExistentes()) + ")"), 0, i);
            grelha.add(escolha, 1, i);
        }
        Label aviso = new Label();
        aviso.setStyle(COR_ERRO);
        grelha.add(aviso, 0, produtos.size(), 2, 1);
        dialogo.getDialogPane().setContent(grelha);

        dialogo.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, evento -> {
            if (escolhas.values().stream().anyMatch(escolha -> escolha.getValue() == null)) {
                aviso.setText("Indique, para cada produto, se é o mesmo produto ou um produto diferente.");
                evento.consume();
            }
        });

        Optional<ButtonType> resposta = dialogo.showAndWait();
        if (resposta.isEmpty() || resposta.get() != ButtonType.OK) {
            return Optional.empty();
        }
        Map<String, Boolean> decisoes = new HashMap<>();
        escolhas.forEach((produto, escolha) -> decisoes.put(produto, OPCAO_MESMO.equals(escolha.getValue())));
        return Optional.of(decisoes);
    }

    /**
     * Pergunta, para cada produto novo, se é consumível (S8-05). É preciso escolher "Sim" ou "Não" em todos:
     * não há resposta por omissão, para a indicação nunca ficar por fazer.
     *
     * @param produtos descrições dos produtos que vão ser criados
     * @return a resposta de cada produto, ou vazio se o utilizador cancelar
     */
    private Optional<Map<String, Boolean>> pedirConsumiveis(List<String> produtos) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Produtos novos");
        dialogo.setHeaderText("Estes produtos vão ser criados em stock. Indique se cada um é consumível "
                + "(gasta-se com o uso, como champô ou sabonete: no check-out sai do stock).");
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grelha = new GridPane();
        grelha.setHgap(12);
        grelha.setVgap(8);
        grelha.setPadding(new Insets(12, 8, 4, 8));
        Map<String, ComboBox<String>> escolhas = new LinkedHashMap<>();
        for (int i = 0; i < produtos.size(); i++) {
            ComboBox<String> escolha = new ComboBox<>(FXCollections.observableArrayList("Sim", "Não"));
            escolha.setPromptText("Consumível?");
            escolhas.put(produtos.get(i), escolha);
            grelha.add(new Label(produtos.get(i)), 0, i);
            grelha.add(escolha, 1, i);
        }
        Label aviso = new Label();
        aviso.setStyle(COR_ERRO);
        grelha.add(aviso, 0, produtos.size(), 2, 1);
        dialogo.getDialogPane().setContent(grelha);

        // Não deixa fechar com OK enquanto houver produtos por indicar.
        dialogo.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, evento -> {
            if (escolhas.values().stream().anyMatch(escolha -> escolha.getValue() == null)) {
                aviso.setText("Indique se cada produto é consumível (Sim ou Não).");
                evento.consume();
            }
        });

        Optional<ButtonType> resposta = dialogo.showAndWait();
        if (resposta.isEmpty() || resposta.get() != ButtonType.OK) {
            return Optional.empty();
        }
        Map<String, Boolean> consumiveis = new HashMap<>();
        escolhas.forEach((produto, escolha) -> consumiveis.put(produto, "Sim".equals(escolha.getValue())));
        return Optional.of(consumiveis);
    }

    /**
     * Pergunta quantas unidades tem uma caixa do produto (S7-02).
     *
     * @param falta linha e produto sem conversão
     * @return a conversão escrita, ou vazio se o utilizador cancelar ou escrever um valor inválido
     */
    private Optional<Integer> pedirConversao(ConversaoEmFaltaException falta) {
        TextInputDialog dialogo = new TextInputDialog();
        dialogo.setTitle("Conversão de caixas");
        dialogo.setHeaderText("Linha " + falta.getNumeroLinha() + ": '" + falta.getProduto() + "' vem em caixas.");
        dialogo.setContentText("1 caixa = quantas unidades?");
        return dialogo.showAndWait()
                .flatMap(resposta -> Utils.converterInteiro(resposta, 1, Artigo.MAX_UNIDADES_POR_CAIXA));
    }

    /** Chamado pelo botão "Rejeitar". */
    @FXML
    private void onRejeitar() {
        ImportacaoFornecedor selecionada = tabelaImportacoes.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Rejeitar ficheiro do fornecedor",
                () -> {
                    controller.rejeitar(selecionada.getId());
                    return null;
                },
                semResultado -> atualizar(() -> mostrar("Ficheiro rejeitado: nada deu entrada em stock.",
                        COR_SUCESSO)),
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    @FXML
    private void onDescarregar() {
        ImportacaoFornecedor selecionada = tabelaImportacoes.getSelectionModel().getSelectedItem();
        if (selecionada == null) {
            return;
        }
        FileChooser escolha = new FileChooser();
        escolha.setTitle("Guardar o ficheiro original");
        escolha.setInitialFileName(selecionada.getNomeFicheiro());
        File destino = escolha.showSaveDialog(labelMensagem.getScene().getWindow());
        if (destino == null) {
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Descarregar ficheiro",
                () -> {
                    controller.descarregar(selecionada.getId(), destino.toPath());
                    return null;
                },
                semResultado -> mostrar("Ficheiro guardado em " + destino.getAbsolutePath(), COR_SUCESSO),
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    private void mostrarSelecionada(ImportacaoFornecedor importacao) {
        limparDetalhe();
        int pedido = ++ultimoDetalhe;
        if (importacao == null) {
            return;
        }
        boolean pendente = importacao.getEstado() == EstadoImportacao.PENDENTE;
        botaoAprovar.setDisable(!pendente);
        botaoRejeitar.setDisable(!pendente);
        botaoDescarregar.setDisable(false);
        labelCabecalho.setText("A carregar...");
        SegundoPlano.executar("Conteúdo do ficheiro do fornecedor", () -> controller.consultarEncomenda(importacao.getId()),
                encomenda -> {
                    if (pedido == ultimoDetalhe) {
                        mostrarEncomenda(importacao, encomenda);
                    }
                },
                erro -> {
                    if (pedido != ultimoDetalhe) {
                        return;
                    }
                    labelCabecalho.setText("");
                    if (erro instanceof XmlInvalidoException invalido) {
                        mostrarErros(invalido);
                    } else {
                        mostrar(erro.getMessage(), COR_ERRO);
                    }
                });
    }

    private void mostrarEncomenda(ImportacaoFornecedor importacao, EncomendaFornecedor encomenda) {
        labelCabecalho.setText("Encomenda " + encomenda.numero() + " de " + encomenda.data().format(FORMATO_DATA)
                + "  |  Fornecedor: " + importacao.getFornecedor().getNome());
        TotaisEncomenda totais = encomenda.totais();
        labelTotais.setText("Total das linhas: " + Utils.formatarMontante(totais.totalLinhas(), totais.moeda())
                + "  |  Total das taxas: " + Utils.formatarMontante(totais.totalTaxas(), totais.moeda())
                + "  |  Total com taxas: " + Utils.formatarMontante(totais.totalComTaxas(), totais.moeda()));
        tabelaLinhas.setItems(FXCollections.observableArrayList(encomenda.linhas()));
    }

    private void mostrarErros(XmlInvalidoException e) {
        areaErros.setText(e.getErros().stream().map(ErroXml::toString)
                .collect(Collectors.joining(System.lineSeparator())));
        areaErros.setVisible(true);
        areaErros.setManaged(true);
        mostrar("O ficheiro já não cumpre o XSD em vigor. Pode rejeitá-lo.", COR_ERRO);
    }

    private void limparDetalhe() {
        botaoAprovar.setDisable(true);
        botaoRejeitar.setDisable(true);
        botaoDescarregar.setDisable(true);
        labelCabecalho.setText("");
        labelTotais.setText("");
        tabelaLinhas.getItems().clear();
        areaErros.clear();
        areaErros.setVisible(false);
        areaErros.setManaged(false);
        mostrar("", COR_NEUTRA);
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }

    private static SimpleStringProperty texto(String valor) {
        return new SimpleStringProperty(valor);
    }

    private static String dinheiro(BigDecimal valor, LinhaEncomenda linha) {
        return Utils.formatarMontante(valor, linha.precoUnitario().preco().moeda());
    }
}
