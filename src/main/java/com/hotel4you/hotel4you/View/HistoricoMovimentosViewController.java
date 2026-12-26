package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoStockController;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * ViewController da janela do histórico de movimentos de um produto ({@code HistoricoMovimentosView.fxml}, S9-08).
 * <p>
 * Depois de escolher o produto, mostra só os movimentos desse produto (entradas, saídas, consumos e devoluções),
 * cada um com a data, a quantidade e a reserva ou o quarto. Sem produto escolhido a lista fica vazia, sempre.
 * As regras estão no {@link GestaoStockController}; a leitura corre em segundo plano.
 */
public class HistoricoMovimentosViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final DateTimeFormatter FORMATO_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String MENSAGEM_SEM_PRODUTO = "Escolha um produto para ver os seus movimentos.";

    private final GestaoStockController controller;

    @FXML
    private ComboBox<Artigo> campoProduto;
    @FXML
    private Label labelMensagem;
    @FXML
    private Label labelResumo;
    @FXML
    private TableColumn<MovimentoStock, String> colunaOrigem;
    @FXML
    private TableView<MovimentoStock> tabelaMovimentos;
    @FXML
    private TableColumn<MovimentoStock, String> colunaData;
    @FXML
    private TableColumn<MovimentoStock, String> colunaTipo;
    @FXML
    private TableColumn<MovimentoStock, String> colunaQuantidade;
    @FXML
    private TableColumn<MovimentoStock, String> colunaReservaQuarto;
    @FXML
    private TableColumn<MovimentoStock, String> colunaDetalhe;
    @FXML
    private TableColumn<MovimentoStock, String> colunaUtilizador;

    /**
     * @param controller controller do stock
     */
    public HistoricoMovimentosViewController(GestaoStockController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        campoProduto.setConverter(new StringConverter<Artigo>() {
            @Override
            public String toString(Artigo artigo) {
                return artigo == null ? "" : artigo.getNome() + " (" + artigo.getUnidade() + ")";
            }

            @Override
            public Artigo fromString(String texto) {
                return null;
            }
        });
        colunaData.setCellValueFactory(c -> texto(c.getValue().getDataHora().format(FORMATO_DATA_HORA)));
        colunaTipo.setCellValueFactory(c -> texto(descreverTipo(c.getValue())));
        colunaQuantidade.setCellValueFactory(c -> texto(c.getValue().getQuantidade() + " "
                + c.getValue().getArtigo().getUnidade()));
        colunaOrigem.setCellValueFactory(c -> texto(c.getValue().descreverOrigem()));
        colunaReservaQuarto.setCellValueFactory(c -> texto(c.getValue().descreverReservaQuarto()));
        colunaDetalhe.setCellValueFactory(c -> texto(c.getValue().getJustificacao()));
        colunaUtilizador.setCellValueFactory(c -> texto(c.getValue().getUtilizador().getNome()));
        tabelaMovimentos.setPlaceholder(new Label(MENSAGEM_SEM_PRODUTO));
        campoProduto.valueProperty().addListener((observavel, antigo, novo) -> carregarMovimentos(novo));
        carregarProdutos();
    }

    /** Chamado pelo botão "Atualizar". */
    @FXML
    private void onAtualizar() {
        carregarProdutos();
    }

    /** Chamado pelo botão "Fechar". */
    @FXML
    private void onFechar() {
        ((Stage) campoProduto.getScene().getWindow()).close();
    }

    private void carregarProdutos() {
        int idEscolhido = campoProduto.getValue() == null ? 0 : campoProduto.getValue().getId();
        SegundoPlano.executar("Produtos do stock", controller::consultarStock,
                artigos -> {
                    campoProduto.setItems(FXCollections.observableArrayList(artigos));
                    Artigo escolhido = null;
                    for (Artigo artigo : artigos) {
                        if (artigo.getId() == idEscolhido) {
                            escolhido = artigo;
                        }
                    }
                    if (escolhido != null && escolhido != campoProduto.getValue()) {
                        campoProduto.setValue(escolhido);   // volta a ler os movimentos pelo listener
                    } else {
                        carregarMovimentos(campoProduto.getValue());
                    }
                },
                erro -> mostrarErro(erro.getMessage()));
    }

    /** Mostra só os movimentos do produto escolhido; sem produto a lista fica vazia. */
    private void carregarMovimentos(Artigo artigo) {
        if (artigo == null) {
            tabelaMovimentos.setItems(FXCollections.observableArrayList(List.of()));
            tabelaMovimentos.setPlaceholder(new Label(MENSAGEM_SEM_PRODUTO));
            labelMensagem.setText("");
            labelResumo.setText("");
            return;
        }
        labelMensagem.setStyle("");
        labelMensagem.setText("A carregar...");
        labelResumo.setText("");
        SegundoPlano.executar("Totais do produto", () -> controller.resumoHistorico(artigo.getId()),
                resumo -> labelResumo.setText(resumo),
                erro -> mostrarErro(erro.getMessage()));
        SegundoPlano.executar("Histórico de movimentos", () -> controller.consultarMovimentos(artigo.getId()),
                movimentos -> {
                    tabelaMovimentos.setItems(FXCollections.observableArrayList(movimentos));
                    tabelaMovimentos.setPlaceholder(new Label("Este produto ainda não tem movimentos."));
                    labelMensagem.setText("");
                },
                erro -> mostrarErro(erro.getMessage()));
    }

    private static String descreverTipo(MovimentoStock movimento) {
        return switch (movimento.getTipo()) {
            case ENTRADA -> "Entrada";
            case SAIDA -> "Saída";
            case UTILIZACAO -> "Consumo";
            case DEVOLUCAO -> "Devolução";
        };
    }

    private void mostrarErro(String mensagem) {
        labelMensagem.setText(mensagem);
        labelMensagem.setStyle(COR_ERRO);
    }

    private static SimpleStringProperty texto(String valor) {
        return new SimpleStringProperty(valor);
    }
}
