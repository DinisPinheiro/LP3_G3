package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.SugestoesQueixasController;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.util.StringConverter;

import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.function.Function;

/**
 * ViewController da consulta das sugestões e queixas pelo gestor ({@code ConsultaSugestoesView.fxml}, S8-02).
 * <p>
 * Filtra por tipo e estado (o filtro é feito no SQL, pelo DAO), mostra o detalhe da escolhida e deixa
 * colocá-la em análise ou marcá-la como tratada. As regras estão no {@link SugestaoQueixa} e as permissões
 * no {@link SugestoesQueixasController}. Tudo corre em segundo plano (S7-05).
 */
public class ConsultaSugestoesViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int RESUMO = 80;

    private final SugestoesQueixasController controller;

    @FXML
    private ComboBox<TipoSugestao> filtroTipo;
    @FXML
    private ComboBox<EstadoSugestao> filtroEstado;
    @FXML
    private TableView<SugestaoQueixa> tabela;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaData;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaTipo;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaEstado;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaCliente;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaReserva;
    @FXML
    private TableColumn<SugestaoQueixa, String> colunaDescricao;
    @FXML
    private TextArea campoDetalhe;
    @FXML
    private Button botaoEmAnalise;
    @FXML
    private Button botaoTratada;
    @FXML
    private Label labelMensagem;

    /**
     * @param controller controller das sugestões e queixas
     */
    public ConsultaSugestoesViewController(SugestoesQueixasController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        // null = "Todos" nos dois filtros.
        filtroTipo.setItems(FXCollections.observableArrayList(Arrays.asList(null, TipoSugestao.SUGESTAO,
                TipoSugestao.RECLAMACAO)));
        filtroTipo.setConverter(comTodos(TipoSugestao::getNome));
        filtroEstado.setItems(FXCollections.observableArrayList(Arrays.asList(null, EstadoSugestao.ABERTA,
                EstadoSugestao.EM_ANALISE, EstadoSugestao.RESOLVIDA)));
        filtroEstado.setConverter(comTodos(EstadoSugestao::getNome));
        filtroTipo.setOnAction(evento -> onAtualizar());
        filtroEstado.setOnAction(evento -> onAtualizar());

        colunaData.setCellValueFactory(c -> texto(c.getValue().getDataHora().format(DATA_HORA)));
        colunaTipo.setCellValueFactory(c -> texto(c.getValue().getTipo().getNome()));
        colunaEstado.setCellValueFactory(c -> texto(c.getValue().getEstado().getNome()));
        colunaCliente.setCellValueFactory(c -> texto(c.getValue().getCliente() == null ? "-"
                : c.getValue().getCliente().getNome()));
        colunaReserva.setCellValueFactory(c -> texto(c.getValue().getIdReserva() == null ? "-"
                : "n.º " + c.getValue().getIdReserva()));
        colunaDescricao.setCellValueFactory(c -> texto(resumo(c.getValue().getDescricao())));
        tabela.getSelectionModel().selectedItemProperty().addListener((observavel, antiga, nova) -> mostrarDetalhe(nova));

        onAtualizar();
    }

    /** Chamado pelo botão "Atualizar" e quando muda um filtro. */
    @FXML
    private void onAtualizar() {
        TipoSugestao tipo = filtroTipo.getValue();
        EstadoSugestao estado = filtroEstado.getValue();
        mostrar("A carregar...", "");
        SegundoPlano.executar("Sugestões e queixas", () -> controller.consultar(tipo, estado),
                lista -> {
                    tabela.setItems(FXCollections.observableArrayList(lista));
                    mostrar(lista.isEmpty() ? "Não há sugestões nem queixas com estes filtros."
                            : lista.size() + " registo(s).", "");
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Colocar em análise". */
    @FXML
    private void onEmAnalise() {
        SugestaoQueixa escolhida = tabela.getSelectionModel().getSelectedItem();
        if (escolhida == null) {
            mostrar("Escolha uma sugestão ou queixa na tabela.", COR_ERRO);
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Colocar sugestão ou queixa em análise",
                () -> controller.colocarEmAnalise(escolhida.getId()),
                atualizada -> depoisDeGravar(atualizada, " ficou em análise."),
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Marcar como tratada". */
    @FXML
    private void onTratada() {
        SugestaoQueixa escolhida = tabela.getSelectionModel().getSelectedItem();
        if (escolhida == null) {
            mostrar("Escolha uma sugestão ou queixa na tabela.", COR_ERRO);
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Marcar sugestão ou queixa como tratada",
                () -> controller.marcarComoTratada(escolhida.getId()),
                atualizada -> depoisDeGravar(atualizada, " foi marcada como tratada."),
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    /** Põe a versão guardada no lugar da antiga, sem voltar a ler a lista, e mostra a mensagem. */
    private void depoisDeGravar(SugestaoQueixa atualizada, String fim) {
        int indice = -1;
        for (int i = 0; i < tabela.getItems().size(); i++) {
            if (tabela.getItems().get(i).getId() == atualizada.getId()) {
                indice = i;
            }
        }
        if (indice >= 0) {
            tabela.getItems().set(indice, atualizada);
            tabela.getSelectionModel().select(indice);
        }
        mostrar(atualizada.getTipo().getNome() + " n.º " + atualizada.getId() + fim, COR_SUCESSO);
    }

    private void mostrarDetalhe(SugestaoQueixa s) {
        if (s == null) {
            campoDetalhe.clear();
            botaoEmAnalise.setDisable(true);
            botaoTratada.setDisable(true);
            return;
        }
        StringBuilder texto = new StringBuilder()
                .append(s.getTipo().getNome()).append(" n.º ").append(s.getId())
                .append(" · ").append(s.getEstado().getNome())
                .append(" · registada a ").append(s.getDataHora().format(DATA_HORA))
                .append(" por ").append(s.getRegistadaPor());
        if (s.getCliente() != null) {
            texto.append("\nCliente: ").append(s.getCliente().getNome());
        }
        if (s.getIdReserva() != null) {
            texto.append(" · reserva n.º ").append(s.getIdReserva());
        }
        if (s.estaTratada()) {
            texto.append("\nTratada a ").append(s.getDataTratamento().format(DATA_HORA))
                    .append(" por ").append(s.getTratadaPor());
        }
        texto.append("\n\n").append(s.getDescricao());
        campoDetalhe.setText(texto.toString());
        botaoEmAnalise.setDisable(s.getEstado() != EstadoSugestao.ABERTA);
        botaoTratada.setDisable(s.estaTratada());
    }

    private static <T> StringConverter<T> comTodos(Function<T, String> nome) {
        return new StringConverter<>() {
            @Override
            public String toString(T valor) {
                return valor == null ? "Todos" : nome.apply(valor);
            }

            @Override
            public T fromString(String texto) {
                return null;
            }
        };
    }

    private static SimpleStringProperty texto(String valor) {
        return new SimpleStringProperty(valor);
    }

    private static String resumo(String descricao) {
        String linha = descricao.replace('\n', ' ');
        return linha.length() <= RESUMO ? linha : linha.substring(0, RESUMO - 1) + "…";
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }
}
