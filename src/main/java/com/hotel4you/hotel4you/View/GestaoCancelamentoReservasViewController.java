package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoReservasController;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.Utils.Utils;
import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.util.Duration;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * ViewController do ecrã de cancelamento e eliminação de reservas
 * ({@code GestaoCancelamentoReservasView.fxml}).
 * <p>
 * S7-05: a lista, o cancelamento e a eliminação correm em segundo plano, para o ecrã não bloquear numa
 * rede lenta. A pesquisa espera 300 ms depois da última tecla antes de ir à base de dados.
 */
public class GestaoCancelamentoReservasViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";
    private static final String COR_NEUTRA = "-fx-text-fill: #555555;";
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final GestaoReservasController controller;

    // Paginação
    private int pagina = 1;
    private final int TAMANHO_PAGINA = 10;
    /** Espera depois da última tecla na pesquisa (S7-05). */
    private final PauseTransition esperaPesquisa = new PauseTransition(Duration.millis(300));
    /** Número do último pedido da lista; respostas de pedidos mais antigos são ignoradas. */
    private int ultimoPedido = 0;

    @FXML
    private TextField campoPesquisa;
    @FXML
    private ListView<Reserva> listaReservas;
    @FXML
    private Button botaoApagar;
    @FXML
    private Label labelPermissoes;
    @FXML
    private Label labelMensagem;
    @FXML
    private Button botaoAnterior;
    @FXML
    private Button botaoSeguinte;
    @FXML
    private Label labelPagina;

    public GestaoCancelamentoReservasViewController(GestaoReservasController controller) {
        this.controller = controller;
    }

    @FXML
    private void initialize() {
        listaReservas.setCellFactory(lista -> new ListCell<Reserva>() {
            @Override
            protected void updateItem(Reserva reserva, boolean vazio) {
                super.updateItem(reserva, vazio);
                if (vazio || reserva == null) {setText(null);
                }

                else {
                    setText(descrever(reserva));
                }
            }
        });

        // Quando pesquisa, volta à primeira página.
        // Só pesquisa quando o utilizador para de escrever (S7-05).
        esperaPesquisa.setOnFinished(evento -> atualizarLista());
        campoPesquisa.textProperty().addListener((observavel, antigo, novo) -> {
            pagina = 1;
            esperaPesquisa.playFromStart();
        });

        boolean gestor = controller.podeApagarReservas();
        botaoApagar.setDisable(!gestor);

        if (gestor) {
            labelPermissoes.setText("Como gestor, pode cancelar reservas e apagar " + "o registo das que ainda não tiveram check-in.");

        } else {
            labelPermissoes.setText("O rececionista pode cancelar reservas a pedido " + "do cliente. Só o gestor pode apagar o registo " + "(o histórico fica guardado).");
        }

        atualizarLista();
    }

    // Cancelar reserva
    @FXML
    private void onCancelar() {
        Reserva reserva = listaReservas.getSelectionModel().getSelectedItem();
        if (reserva == null) {
            mostrar("Escolha uma reserva na lista.", COR_ERRO);
            return;
        }
        boolean comCheckIn = reserva.getEstado() == EstadoReserva.CHECK_IN;
        String aviso = comCheckIn
                ? "\n\nEsta reserva já tem check-in: o cartão é desativado, os consumíveis contam como gastos "
                  + "e os restantes produtos voltam ao stock."
                : "";
        boolean confirmado = confirmar("Cancelar a reserva n.º " + reserva.getId() + " de " + reserva.getCliente().getNome() + " (" + reserva.getQuarto() + ")?" + aviso);

        if (!confirmado) {
            mostrar("Cancelamento anulado.", COR_NEUTRA);
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Cancelar reserva",
                () -> {
                    controller.cancelarReserva(reserva.getId());
                    return null;
                },
                semResultado -> {
                    mostrar("Reserva n.º " + reserva.getId() + " cancelada. O " + reserva.getQuarto() + " ficou disponível entre " + reserva.getDataEntrada().format(FORMATO_DATA) + " e " + reserva.getDataSaida().format(FORMATO_DATA) + ".", COR_SUCESSO);
                    atualizarLista();
                },
                erro -> mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                        ? erro.getMessage()
                        : "Não foi possível cancelar a reserva: " + erro.getMessage(), COR_ERRO));
    }

    // Apagar reserva
    @FXML
    private void onApagar() {
        Reserva reserva = listaReservas.getSelectionModel().getSelectedItem();
        if (reserva == null) {
            mostrar("Escolha uma reserva na lista.", COR_ERRO);
            return;
        }

        boolean confirmado = confirmar("Apagar o registo da reserva n.º " + reserva.getId() + " de " + reserva.getCliente().getNome() + "? Esta ação não se pode desfazer.");

        if (!confirmado) {
            mostrar("Eliminação anulada.", COR_NEUTRA);
            return;
        }
        SegundoPlano.gravar(labelMensagem, "Apagar reserva",
                () -> {
                    controller.apagarReserva(reserva.getId());
                    return null;
                },
                semResultado -> {
                    mostrar("Registo da reserva n.º " + reserva.getId() + " apagado.", COR_SUCESSO);
                    atualizarLista();
                },
                erro -> mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                        ? erro.getMessage()
                        : "Não foi possível apagar a reserva: " + erro.getMessage(), COR_ERRO));
    }

    // Voltar ao menu
    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    // Caixa de confirmação
    private boolean confirmar(String texto) {
        ButtonType sim = new ButtonType("Sim", ButtonBar.ButtonData.YES);
        ButtonType nao = new ButtonType("Não", ButtonBar.ButtonData.NO);
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, texto, sim, nao);
        alerta.setTitle("Hotel4You");
        alerta.setHeaderText(null);

        return alerta.showAndWait().filter(botao -> botao == sim).isPresent();
    }

    // Atualiza a lista com paginação (a consulta corre em segundo plano)
    private void atualizarLista() {
        esperaPesquisa.stop();
        int pedido = ++ultimoPedido;
        String pesquisa = campoPesquisa.getText();
        labelPagina.setText("A carregar...");
        SegundoPlano.executar("Reservas para cancelar", () -> controller.consultarReservas(pesquisa),
                reservas -> {
                    if (pedido == ultimoPedido) {
                        mostrarPagina(reservas);
                    }
                },
                erro -> {
                    if (pedido == ultimoPedido) {
                        labelPagina.setText("");
                        mostrar(erro.getMessage(), COR_ERRO);
                    }
                });
    }

    private void mostrarPagina(List<Reserva> reservas) {
        int totalReservas = reservas.size();
        int totalPaginas = (totalReservas + TAMANHO_PAGINA - 1) / TAMANHO_PAGINA;

        if (totalPaginas == 0) {
            totalPaginas = 1;
        }

        if (pagina > totalPaginas) {
            pagina = totalPaginas;
        }

        int inicio = (pagina - 1) * TAMANHO_PAGINA;
        int fim = inicio + TAMANHO_PAGINA;
        if (fim > totalReservas) {
            fim = totalReservas;
        }

        List<Reserva> reservasPagina = new ArrayList<>();

        for (int i = inicio; i < fim; i++) {
            reservasPagina.add(reservas.get(i));
        }

        listaReservas.setItems(FXCollections.observableArrayList(reservasPagina));
        labelPagina.setText("Página " + pagina + " de " + totalPaginas + " (" + totalReservas + " reservas)");
        botaoAnterior.setDisable(pagina <= 1);
        botaoSeguinte.setDisable(pagina >= totalPaginas);
    }

    // Página anterior
    @FXML
    private void anterior() {

        if (pagina > 1) {
            pagina--;
            atualizarLista();
        }
    }

    // Página seguinte
    @FXML
    private void seguinte() {
        if (!botaoSeguinte.isDisabled()) {
            pagina++;
            atualizarLista();
        }
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }

    private static String descrever(Reserva reserva) {
        return "N.º " + reserva.getId() + "  |  " + reserva.getCliente().getNome() + "  |  " + reserva.getQuarto() + "  |  " + reserva.getDataEntrada().format(FORMATO_DATA) + " a " + reserva.getDataSaida().format(FORMATO_DATA) + "  |  " + Utils.formatarPreco(reserva.calcularTotal()) + "  |  " + descreverEstado(reserva.getEstado());
    }

    private static String descreverEstado(EstadoReserva estado) {
        switch (estado) {
            case PENDENTE:
                return "Reservado (pendente de check-in)";
            case CHECK_IN:
                return "Check-in efetuado";
            case CHECK_OUT:
                return "Check-out efetuado";
            case CANCELADA:
                return "Cancelada";
            default:
                return "";
        }
    }
}