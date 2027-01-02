package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.EdicaoReservaController;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Janela de consulta e edição de reservas.
 * <p>
 * S6-05: nas reservas pendentes ou com check-in também se muda a quantidade dos produtos do stock
 * (por exemplo, 1 toalha para uma só pessoa num quarto duplo); o stock disponível é ajustado.
 * <p>
 * S7-05: as consultas e as alterações correm em segundo plano, para a janela não bloquear numa rede lenta.
 */
public class EdicaoReservaViewController {

    private final EdicaoReservaController controller;
    private Reserva reservaSelecionada;

    @FXML
    private ListView<Reserva> listaReservas;
    @FXML
    private Label labelHospede;
    @FXML
    private Label labelQuarto;
    @FXML
    private Label labelDatas;
    @FXML
    private Label labelEstado;
    @FXML
    private Label labelTotal;
    @FXML
    private Label labelMensagem;
    @FXML
    private ListView<String> listaServicos;
    @FXML
    private ListView<String> listaProdutos;
    @FXML
    private ComboBox<Servico> campoServico;
    @FXML
    private TextField campoQuantidade;
    @FXML
    private DatePicker campoEntrada;
    @FXML
    private DatePicker campoSaida;
    @FXML
    private Button botaoAlterarDatas;
    @FXML
    private Button botaoAdicionar;
    @FXML
    private Button botaoRemover;
    @FXML
    private ComboBox<Artigo> campoProduto;
    @FXML
    private TextField campoQuantidadeProduto;
    @FXML
    private Button botaoAlterarProduto;
    @FXML
    private Button botaoRemoverProduto;
    @FXML
    private VBox painelEstacionamento;
    @FXML
    private Label labelTicket;
    @FXML
    private ImageView imagemQr;

    public EdicaoReservaViewController(EdicaoReservaController controller) {
        this.controller = controller;
    }

    /**
     * Prepara a janela.
     */
    @FXML
    private void initialize() {

        campoServico.setConverter(new StringConverter<Servico>() {

            @Override
            public String toString(Servico servico) {
                if (servico == null) {
                    return "";
                }

                return servico.getNome() + " - " + servico.getValor() + " €";
            }

            @Override
            public Servico fromString(String texto) {
                return null;
            }
        });

        SeletorData.configurar(campoEntrada, 0, () -> { });
        SeletorData.configurar(campoSaida, 1, () -> { });

        listaReservas.setCellFactory(lista ->
                new javafx.scene.control.ListCell<Reserva>() {

                    @Override
                    protected void updateItem(Reserva reserva, boolean vazio) {
                        super.updateItem(reserva, vazio);

                        if (vazio || reserva == null) {
                            setText(null);
                        } else {
                            setText("Reserva " + reserva.getId() + " - " + reserva.getCliente().getNome() + " - Quarto " + reserva.getQuarto().getNumero() + " - " + reserva.getEstado());
                        }
                    }
                }
        );

        campoProduto.setConverter(new StringConverter<Artigo>() {

            @Override
            public String toString(Artigo artigo) {
                if (artigo == null) {
                    return "";
                }
                return artigo.getNome() + " (disponível: " + artigo.getQuantidadeDisponivel() + " " + artigo.getUnidade() + ")";
            }

            @Override
            public Artigo fromString(String texto) {
                return null;
            }
        });

        // Ao escolher um produto da reserva, preenche o produto e a quantidade para os alterar.
        listaProdutos.getSelectionModel().selectedIndexProperty().addListener((observavel, anterior, atual) -> {
            int indice = atual.intValue();
            if (reservaSelecionada == null || indice < 0 || indice >= reservaSelecionada.getProdutos().size()) {
                return;
            }
            ProdutoReserva produto = reservaSelecionada.getProdutos().get(indice);
            for (Artigo artigo : campoProduto.getItems()) {
                if (artigo.getId() == produto.getArtigo().getId()) {
                    campoProduto.setValue(artigo);
                }
            }
            campoQuantidadeProduto.setText(String.valueOf(produto.getQuantidade()));
        });

        listaReservas.getSelectionModel().selectedItemProperty().addListener((observavel, anterior, atual) -> {
            if (atual != null) {
                mostrarReserva(atual.getId());
            }
        });

        atualizarReservas();
    }

    /**
     * Atualiza a lista de reservas (em segundo plano, S7-05).
     */
    @FXML
    private void atualizarReservas() {
        SegundoPlano.executar("Reservas para editar", controller::listarReservas,
                reservas -> listaReservas.setItems(FXCollections.observableArrayList(reservas)),
                erro -> labelMensagem.setText(erro.getMessage()));
    }

    /** O que a janela precisa de ler para mostrar uma reserva, lido de uma vez em segundo plano. */
    private record DadosReserva(Reserva reserva, List<Servico> servicos, List<Artigo> produtos) {
    }

    /**
     * Mostra todos os detalhes da reserva.
     */
    private void mostrarReserva(int id) {
        mostrarReserva(id, reserva -> { });
    }

    /**
     * Lê a reserva, os serviços e os produtos em segundo plano e mostra-os. Depois chama {@code depois}
     * (por exemplo, para mostrar a mensagem de sucesso de uma alteração).
     */
    private void mostrarReserva(int id, Consumer<Reserva> depois) {
        SegundoPlano.executar("Detalhes da reserva",
                () -> new DadosReserva(controller.consultarReserva(id), controller.listarServicos(),
                        controller.listarProdutosStock()),
                dados -> {
                    preencherReserva(dados);
                    depois.accept(dados.reserva());
                },
                erro -> labelMensagem.setText(erro.getMessage()));
    }

    private void preencherReserva(DadosReserva dados) {
        reservaSelecionada = dados.reserva();
        labelHospede.setText("Hóspede: " + reservaSelecionada.getCliente().getNome());
        labelQuarto.setText("Quarto: " + reservaSelecionada.getQuarto().getNumero() + " - " + reservaSelecionada.getQuarto().getTipo());
        labelDatas.setText("Entrada: " + reservaSelecionada.getDataEntrada() + " | Saída: " + reservaSelecionada.getDataSaida());
        labelEstado.setText("Estado: " + reservaSelecionada.getEstado());

        atualizarDetalhes();
        mostrarEstacionamento(reservaSelecionada);
        boolean podeEditarDatas = reservaSelecionada.podeEditarDatas();
        boolean aposCheckIn = reservaSelecionada.getEstado() == com.hotel4you.hotel4you.Model.enums.EstadoReserva.CHECK_IN;
        campoEntrada.setValue(reservaSelecionada.getDataEntrada());
        campoSaida.setValue(reservaSelecionada.getDataSaida());
        // Depois do check-in só se pode mudar a saída.
        campoEntrada.setDisable(!podeEditarDatas || aposCheckIn);
        campoSaida.setDisable(!podeEditarDatas);
        botaoAlterarDatas.setDisable(!podeEditarDatas);
        boolean podeEditar = reservaSelecionada.podeEditarServicos();

        botaoAdicionar.setDisable(!podeEditar);
        botaoRemover.setDisable(!podeEditar);
        campoServico.setDisable(!podeEditar);
        campoQuantidade.setDisable(!podeEditar);
        campoServico.setItems(FXCollections.observableArrayList(dados.servicos()));

        boolean podeEditarProdutos = reservaSelecionada.podeEditarProdutos();
        botaoAlterarProduto.setDisable(!podeEditarProdutos);
        botaoRemoverProduto.setDisable(!podeEditarProdutos);
        campoProduto.setDisable(!podeEditarProdutos);
        campoQuantidadeProduto.setDisable(!podeEditarProdutos);
        campoProduto.setItems(FXCollections.observableArrayList(dados.produtos()));

        if (podeEditar) {
            labelMensagem.setText("Pode acrescentar ou remover serviços, alterar os produtos e alterar as datas.");
        } else if (podeEditarProdutos) {
            labelMensagem.setText("Os produtos e as datas podem ser alterados.");
        } else {
            labelMensagem.setText("Esta reserva não pode ser editada.");
        }
    }

    /**
     * S10-10: pede o ticket em segundo plano, à parte, para a reserva aparecer mesmo que a API falhe.
     * Sem ticket o painel fica escondido.
     */
    private void mostrarEstacionamento(Reserva reserva) {
        boolean temTicket = reserva.getTicketEstacionamento() != null;
        painelEstacionamento.setVisible(temTicket);
        painelEstacionamento.setManaged(temTicket);
        imagemQr.setImage(null);
        if (!temTicket) {
            return;
        }
        labelTicket.setText("A consultar o ticket...");
        SegundoPlano.executar("Ticket de estacionamento", () -> controller.consultarEstacionamento(reserva),
                resultado -> {
                    // Entretanto o utilizador pode ter escolhido outra reserva.
                    if (reservaSelecionada.getId() == reserva.getId()) {
                        resultado.ifPresent(this::preencherTicket);
                    }
                },
                erro -> {
                    if (reservaSelecionada.getId() == reserva.getId()) {
                        labelTicket.setText(erro.getMessage());
                    }
                });
    }

    private void preencherTicket(TicketComQr dados) {
        Ticket t = dados.ticket();
        DateTimeFormatter formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        labelTicket.setText("Lugar: " + t.lugar()
                + "\nMatrícula: " + (t.matricula() == null ? "não disponível" : t.matricula())
                + "\nInício: " + t.inicio().format(formato)
                + "\nFim: " + t.fim().format(formato)
                + (t.ativo() ? "" : "\nTicket inutilizado"));
        imagemQr.setImage(new Image(new ByteArrayInputStream(dados.qr())));
    }

    /**
     * Atualiza os serviços, produtos e preço.
     */
    private void atualizarDetalhes() {
        listaServicos.getItems().clear();
        listaProdutos.getItems().clear();

        for (ConsumoServico consumo : reservaSelecionada.getConsumos()) {
            listaServicos.getItems().add(consumo.getServico().getNome() + " | Quantidade: " + consumo.getQuantidade() + " | Total: " + consumo.total(reservaSelecionada.getNoites()) + " €");
        }

        for (ProdutoReserva produto : reservaSelecionada.getProdutos()) {
            listaProdutos.getItems().add(produto.getArtigo().getNome() + " | Quantidade: " + produto.getQuantidade());
        }

        labelTotal.setText("Valor total: " + reservaSelecionada.calcularTotal() + " €");
    }

    /**
     * Grava uma alteração da reserva em segundo plano e, se correr bem, volta a ler a reserva e mostra
     * a mensagem (S7-05).
     */
    private void gravarAlteracao(String descricao, Runnable alteracao, int id, Function<Reserva, String> mensagem) {
        labelMensagem.setText("A gravar...");
        SegundoPlano.gravar(labelMensagem, descricao,
                () -> {
                    alteracao.run();
                    return null;
                },
                semResultado -> mostrarReserva(id, reserva -> labelMensagem.setText(mensagem.apply(reserva))),
                erro -> labelMensagem.setText(erro.getMessage()));
    }

    /**
     * Acrescenta um serviço à reserva.
     */
    @FXML
    private void onAdicionarServico() {

        if (reservaSelecionada == null) {
            labelMensagem.setText("Selecione uma reserva.");
            return;
        }

        Servico servico = campoServico.getValue();
        int quantidade;
        try {
            quantidade = Integer.parseInt(campoQuantidade.getText().trim());
        }

        catch (NumberFormatException e) {
            labelMensagem.setText("Introduza uma quantidade válida.");
            return;
        }

        int id = reservaSelecionada.getId();
        gravarAlteracao("Adicionar serviço à reserva", () -> controller.adicionarServico(id, servico, quantidade), id,
                reserva -> {
                    campoQuantidade.clear();
                    campoServico.getSelectionModel().clearSelection();
                    return "Serviço adicionado com sucesso.";
                });
    }

    /**
     * Remove o serviço selecionado.
     */
    @FXML
    private void onRemoverServico() {

        if (reservaSelecionada == null) {
            labelMensagem.setText("Selecione uma reserva.");
            return;
        }

        int indice = listaServicos.getSelectionModel()
                .getSelectedIndex();

        if (indice < 0) {
            labelMensagem.setText("Selecione um serviço para remover.");
            return;
        }

        int id = reservaSelecionada.getId();
        gravarAlteracao("Remover serviço da reserva", () -> controller.removerServico(id, indice), id,
                reserva -> "Serviço removido com sucesso.");
    }

    /**
     * Muda a quantidade do produto escolhido na reserva (ou junta-o, se ainda não estiver).
     * Com quantidade 0 o produto sai da reserva.
     */
    @FXML
    private void onAlterarProduto() {

        if (reservaSelecionada == null) {
            labelMensagem.setText("Selecione uma reserva.");
            return;
        }

        Artigo artigo = campoProduto.getValue();
        if (artigo == null) {
            labelMensagem.setText("Escolha um produto do stock.");
            return;
        }

        int quantidade;
        try {
            quantidade = Integer.parseInt(campoQuantidadeProduto.getText().trim());
        }

        catch (NumberFormatException e) {
            labelMensagem.setText("Introduza uma quantidade válida (0 retira o produto).");
            return;
        }

        int id = reservaSelecionada.getId();
        gravarAlteracao("Alterar produto da reserva", () -> controller.alterarProduto(id, artigo.getId(), quantidade), id,
                reserva -> {
                    campoQuantidadeProduto.clear();
                    return quantidade == 0 ? "Produto retirado da reserva." : "Quantidade do produto alterada.";
                });
    }

    /**
     * Retira da reserva o produto selecionado na lista; com check-in volta ao stock disponível.
     */
    @FXML
    private void onRemoverProduto() {

        if (reservaSelecionada == null) {
            labelMensagem.setText("Selecione uma reserva.");
            return;
        }

        int indice = listaProdutos.getSelectionModel().getSelectedIndex();
        if (indice < 0) {
            labelMensagem.setText("Selecione um produto para remover.");
            return;
        }

        ProdutoReserva produto = reservaSelecionada.getProdutos().get(indice);
        int id = reservaSelecionada.getId();
        gravarAlteracao("Retirar produto da reserva",
                () -> controller.alterarProduto(id, produto.getArtigo().getId(), 0), id,
                reserva -> "Produto retirado da reserva.");
    }

    /**
     * Altera as datas da reserva selecionada (S6-08).
     */
    @FXML
    private void onAlterarDatas() {

        if (reservaSelecionada == null) {
            labelMensagem.setText("Selecione uma reserva.");
            return;
        }

        LocalDate entrada = SeletorData.ler(campoEntrada).orElse(null);
        LocalDate saida = SeletorData.ler(campoSaida).orElse(null);

        if (entrada == null || saida == null) {
            labelMensagem.setText("Indique as datas de entrada e de saída (dd/mm/aaaa).");
            return;
        }

        int id = reservaSelecionada.getId();
        gravarAlteracao("Alterar datas da reserva", () -> controller.alterarDatas(id, entrada, saida), id,
                reserva -> {
                    atualizarReservas();
                    return "Datas alteradas com sucesso. Novo valor total: " + reserva.calcularTotal() + " €.";
                });
    }

    /**
     * Volta ao menu principal.
     */
    @FXML
    private void onVoltar() {

        Navegador.mudarPara(
                "MenuPrincipalView.fxml",
                "Hotel4You"
        );
    }
}
