package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.SugestoesQueixasController;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.format.DateTimeFormatter;

/**
 * ViewController do registo de sugestões e queixas ({@code RegistoSugestaoView.fxml}, S8-02).
 * <p>
 * Só lê os campos e mostra mensagens: as regras estão no {@link SugestaoQueixa} e as permissões no
 * {@link SugestoesQueixasController}. As leituras e a gravação correm em segundo plano (S7-05); a pesquisa
 * de clientes espera 300 ms depois da última tecla.
 */
public class RegistoSugestaoViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SugestoesQueixasController controller;
    private final PauseTransition esperaPesquisa = new PauseTransition(Duration.millis(300));
    /** Número da última pesquisa pedida; as respostas de pesquisas mais antigas são ignoradas. */
    private int ultimaPesquisa = 0;

    @FXML
    private TextField campoPesquisa;
    @FXML
    private ListView<Cliente> listaClientes;
    @FXML
    private Label labelCliente;
    @FXML
    private ComboBox<Reserva> campoReserva;
    @FXML
    private ComboBox<TipoSugestao> campoTipo;
    @FXML
    private TextArea campoDescricao;
    @FXML
    private Label labelCaracteres;
    @FXML
    private Label labelMensagem;

    /**
     * @param controller controller das sugestões e queixas
     */
    public RegistoSugestaoViewController(SugestoesQueixasController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        listaClientes.setCellFactory(lista -> new ListCell<Cliente>() {
            @Override
            protected void updateItem(Cliente cliente, boolean vazio) {
                super.updateItem(cliente, vazio);
                setText(vazio || cliente == null ? null : cliente.getNome() + "  (" + cliente.getDocumento() + ")");
            }
        });
        listaClientes.getSelectionModel().selectedItemProperty()
                .addListener((observavel, antigo, novo) -> clienteEscolhido(novo));

        campoReserva.setConverter(new StringConverter<>() {
            @Override
            public String toString(Reserva reserva) {
                return reserva == null ? "" : "N.º " + reserva.getId() + " · quarto " + reserva.getQuarto().getNumero()
                        + " · " + reserva.getDataEntrada().format(DATA) + " a " + reserva.getDataSaida().format(DATA)
                        + " · " + reserva.getEstado();
            }

            @Override
            public Reserva fromString(String texto) {
                return null;
            }
        });
        campoTipo.setItems(FXCollections.observableArrayList(TipoSugestao.values()));

        campoDescricao.textProperty().addListener((observavel, antigo, novo) -> atualizarContador());
        atualizarContador();

        esperaPesquisa.setOnFinished(evento -> pesquisar());
        campoPesquisa.textProperty().addListener((observavel, antigo, novo) -> esperaPesquisa.playFromStart());
        pesquisar();
    }

    /** Chamado pelo botão "Registar". */
    @FXML
    private void onRegistar() {
        Cliente cliente = listaClientes.getSelectionModel().getSelectedItem();
        Reserva reserva = campoReserva.getValue();
        TipoSugestao tipo = campoTipo.getValue();
        String descricao = campoDescricao.getText();
        mostrar("A registar...", "");
        SegundoPlano.gravar(labelMensagem, "Registar sugestão ou queixa",
                () -> controller.registar(tipo, cliente == null ? null : cliente.getId(),
                        reserva == null ? null : reserva.getId(), descricao),
                registada -> {
                    limparFormulario();
                    mostrar(registada.getTipo().getNome() + " n.º " + registada.getId() + " registada para "
                            + registada.getCliente().getNome() + ". O gestor vai tratá-la.", COR_SUCESSO);
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Sem reserva". */
    @FXML
    private void onSemReserva() {
        campoReserva.getSelectionModel().clearSelection();
        campoReserva.setValue(null);
    }

    /** Chamado pelo botão "Limpar". */
    @FXML
    private void onLimpar() {
        limparFormulario();
        labelMensagem.setText("");
    }

    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    private void pesquisar() {
        esperaPesquisa.stop();
        int pedido = ++ultimaPesquisa;
        String texto = campoPesquisa.getText();
        SegundoPlano.executar("Pesquisa de clientes (sugestões)", () -> controller.pesquisarClientes(texto),
                clientes -> {
                    if (pedido == ultimaPesquisa) {
                        listaClientes.setItems(FXCollections.observableArrayList(clientes));
                    }
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** Mostra o cliente escolhido e lê as reservas dele em segundo plano. */
    private void clienteEscolhido(Cliente cliente) {
        campoReserva.setValue(null);
        campoReserva.getItems().clear();
        if (cliente == null) {
            labelCliente.setText("Nenhum cliente escolhido.");
            return;
        }
        labelCliente.setText("Cliente: " + cliente.getNome());
        SegundoPlano.executar("Reservas do cliente (sugestões)", () -> controller.reservasDoCliente(cliente.getId()),
                reservas -> {
                    if (cliente.equals(listaClientes.getSelectionModel().getSelectedItem())) {
                        campoReserva.setItems(FXCollections.observableArrayList(reservas));
                    }
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    private void atualizarContador() {
        int tamanho = campoDescricao.getText() == null ? 0 : campoDescricao.getText().trim().length();
        labelCaracteres.setText(tamanho + " / " + SugestaoQueixa.MAX_DESCRICAO + " caracteres");
        labelCaracteres.setStyle(tamanho > SugestaoQueixa.MAX_DESCRICAO ? COR_ERRO : "-fx-text-fill: #555555;");
    }

    private void limparFormulario() {
        campoDescricao.clear();
        campoTipo.setValue(null);
        onSemReserva();
        listaClientes.getSelectionModel().clearSelection();
        campoPesquisa.requestFocus();
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }
}
