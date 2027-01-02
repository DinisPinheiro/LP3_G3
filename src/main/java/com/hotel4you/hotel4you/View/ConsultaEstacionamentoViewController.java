package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.EstacionamentoController;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.TicketCliente;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.Utils.Utils;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.time.format.DateTimeFormatter;
import java.util.function.Function;

/**
 * ViewController da consulta do estacionamento ({@code ConsultaEstacionamentoView.fxml}, S10-12): os tickets de
 * todos os clientes, com filtro por estado, e a ocupação dos lugares. As permissões estão no
 * {@link EstacionamentoController}. As consultas correm em segundo plano.
 */
public class ConsultaEstacionamentoViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String TODOS = "Todos";
    private static final String ATIVOS = "Ativos";
    private static final String INATIVOS = "Inativos";

    private final EstacionamentoController controller;

    @FXML
    private ComboBox<String> filtroEstado;
    @FXML
    private TableView<TicketCliente> tabelaTickets;
    @FXML
    private TableColumn<TicketCliente, String> colunaLugar;
    @FXML
    private TableColumn<TicketCliente, String> colunaCliente;
    @FXML
    private TableColumn<TicketCliente, String> colunaMatricula;
    @FXML
    private TableColumn<TicketCliente, String> colunaInicio;
    @FXML
    private TableColumn<TicketCliente, String> colunaFim;
    @FXML
    private TableColumn<TicketCliente, String> colunaEstado;
    @FXML
    private Label labelTickets;
    @FXML
    private TableView<Lugar> tabelaLugares;
    @FXML
    private TableColumn<Lugar, String> colunaCodigo;
    @FXML
    private TableColumn<Lugar, String> colunaTipo;
    @FXML
    private TableColumn<Lugar, String> colunaPreco;
    @FXML
    private TableColumn<Lugar, String> colunaOcupacao;
    @FXML
    private Label labelLugares;

    /**
     * @param controller controller da consulta do estacionamento
     */
    public ConsultaEstacionamentoViewController(EstacionamentoController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        filtroEstado.setItems(FXCollections.observableArrayList(TODOS, ATIVOS, INATIVOS));
        filtroEstado.setValue(TODOS);
        filtroEstado.setOnAction(evento -> atualizarTickets());

        mostrarEm(colunaLugar, t -> t.ticket().lugar());
        mostrarEm(colunaCliente, TicketCliente::cliente);
        mostrarEm(colunaMatricula, t -> t.ticket().matricula());
        mostrarEm(colunaInicio, t -> t.ticket().inicio().format(DATA_HORA));
        mostrarEm(colunaFim, t -> t.ticket().fim().format(DATA_HORA));
        mostrarEm(colunaEstado, t -> t.ticket().ativo() ? "Ativo" : "Inativo");

        mostrarEm(colunaCodigo, Lugar::codigo);
        mostrarEm(colunaTipo, l -> l.interior() ? "Interior" : "Exterior");
        mostrarEm(colunaPreco, l -> Utils.formatarPreco(l.preco()));
        mostrarEm(colunaOcupacao, l -> l.ocupado() ? "Ocupado" : "Livre");

        onAtualizar();
    }

    /** Chamado pelo botão "Atualizar": volta a pedir os tickets e os lugares. */
    @FXML
    private void onAtualizar() {
        atualizarTickets();
        mostrar(labelLugares, "A carregar...", "");
        SegundoPlano.executar("Ocupação do estacionamento", controller::consultarLugares,
                lugares -> {
                    tabelaLugares.setItems(FXCollections.observableArrayList(lugares));
                    long ocupados = lugares.stream().filter(Lugar::ocupado).count();
                    mostrar(labelLugares, ocupados + " de " + lugares.size() + " lugar(es) ocupado(s).", "");
                },
                erro -> mostrar(labelLugares, erro.getMessage(), COR_ERRO));
    }

    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    private void atualizarTickets() {
        String filtro = filtroEstado.getValue();
        Boolean ativos = TODOS.equals(filtro) ? null : Boolean.valueOf(ATIVOS.equals(filtro));
        mostrar(labelTickets, "A carregar...", "");
        SegundoPlano.executar("Tickets de estacionamento", () -> controller.consultarTickets(ativos),
                tickets -> {
                    tabelaTickets.setItems(FXCollections.observableArrayList(tickets));
                    mostrar(labelTickets, tickets.isEmpty() ? "Não há tickets com este filtro."
                            : tickets.size() + " ticket(s).", "");
                },
                erro -> mostrar(labelTickets, erro.getMessage(), COR_ERRO));
    }

    private static <T> void mostrarEm(TableColumn<T, String> coluna, Function<T, String> valor) {
        coluna.setCellValueFactory(celula -> new SimpleStringProperty(valor.apply(celula.getValue())));
    }

    private static void mostrar(Label label, String texto, String estilo) {
        label.setText(texto);
        label.setStyle(estilo);
    }
}
