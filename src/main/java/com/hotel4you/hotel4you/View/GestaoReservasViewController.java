package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoClientesController;
import com.hotel4you.hotel4you.Controller.GestaoReservasController;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.LugarDisponivel;
import com.hotel4you.hotel4you.Model.estacionamento.PedidoEstacionamento;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.Utils.Utils;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * ViewController do ecrã de criação de reservas ({@code GestaoReservasView.fxml}).
 * <p>
 * Passos: escolher o cliente (lista paginada na base de dados), indicar as datas (escritas como dd/mm/aaaa ou
 * escolhidas no calendário) e o tipo de quarto, ver os quartos disponíveis, escolher um, juntar
 * serviços, extras e produtos com a quantidade (opcional, S5-06) e criar a reserva. Só lê os campos
 * e mostra mensagens; as regras (disponibilidade, datas, stock, permissões) estão no
 * {@link GestaoReservasController} e o valor total é calculado pelo model.
 * <p>
 * S10-08 e S10-09: no passo 5, opcional, escolhe-se um lugar de estacionamento e escreve-se a matrícula. Depois
 * de a reserva ser criada mostra-se o código QR do ticket.
 * <p>
 * S7-05: as consultas e a criação da reserva correm em segundo plano, para o ecrã não bloquear numa
 * rede lenta.
 */
public class GestaoReservasViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";
    private static final String COR_NEUTRA = "-fx-text-fill: #555555;";
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String MENSAGEM_DATAS =
            "Escolha as datas no calendário ou escreva-as no formato dd/mm/aaaa.";

    /** Quantos clientes aparecem em cada página da lista. */
    private static final int CLIENTES_POR_PAGINA = 5;
    /** Quantidade máxima aceite de um serviço ou extra numa reserva. */
    private static final int QUANTIDADE_MAXIMA = 999;

    private final GestaoReservasController controller;
    private final GestaoClientesController clientesController;
    /** Serviços e extras já escolhidos para a reserva que está a ser criada. */
    private final List<ConsumoServico> servicosEscolhidos = new ArrayList<>();
    /** Produtos do stock já escolhidos para a reserva que está a ser criada. */
    private final List<ProdutoReserva> produtosEscolhidos = new ArrayList<>();

    private PaginadorClientes paginador;

    @FXML
    private TextField campoPesquisaCliente;
    @FXML
    private ListView<Cliente> listaClientes;
    @FXML
    private Button botaoAnterior;
    @FXML
    private Label labelPagina;
    @FXML
    private Button botaoSeguinte;
    @FXML
    private DatePicker campoEntrada;
    @FXML
    private DatePicker campoSaida;
    @FXML
    private ComboBox<TipoQuarto> campoTipo;
    @FXML
    private ListView<Quarto> listaQuartos;
    @FXML
    private ComboBox<Servico> campoServico;
    @FXML
    private TextField campoQuantidadeServico;
    @FXML
    private ComboBox<Artigo> campoProduto;
    @FXML
    private TextField campoQuantidadeProduto;
    @FXML
    private ListView<String> listaExtras;
    @FXML
    private ListView<LugarDisponivel> listaLugares;
    @FXML
    private TextField campoMatricula;
    @FXML
    private Label labelEstacionamento;
    @FXML
    private VBox painelQr;
    @FXML
    private ImageView imagemQr;
    @FXML
    private Label labelValor;
    @FXML
    private Label labelMensagem;

    /**
     * @param controller         controller que cria reservas
     * @param clientesController controller usado para procurar o cliente da reserva
     */
    public GestaoReservasViewController(GestaoReservasController controller,
                                        GestaoClientesController clientesController) {
        this.controller = controller;
        this.clientesController = clientesController;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        campoTipo.setItems(FXCollections.observableArrayList(TipoQuarto.values()));
        campoTipo.setConverter(new StringConverter<TipoQuarto>() {
            @Override
            public String toString(TipoQuarto tipo) {
                return tipo == null ? "" : tipo.getNome();
            }

            @Override
            public TipoQuarto fromString(String texto) {
                return null;
            }
        });
        listaClientes.setCellFactory(lista -> new ListCell<Cliente>() {
            @Override
            protected void updateItem(Cliente cliente, boolean vazio) {
                super.updateItem(cliente, vazio);
                setText(vazio || cliente == null ? null : cliente.getNome() + "  |  NIF/Doc: " + cliente.getDocumento());
            }
        });
        listaQuartos.setCellFactory(lista -> new ListCell<Quarto>() {
            @Override
            protected void updateItem(Quarto quarto, boolean vazio) {
                super.updateItem(quarto, vazio);
                setText(vazio || quarto == null ? null : descrever(quarto));
            }
        });
        listaLugares.setCellFactory(lista -> new ListCell<LugarDisponivel>() {
            @Override
            protected void updateItem(LugarDisponivel lugar, boolean vazio) {
                super.updateItem(lugar, vazio);
                setText(vazio || lugar == null ? null : descrever(lugar));
                setDisable(!vazio && lugar != null && !lugar.livre());   // os ocupados veem-se, mas não se escolhem
            }
        });
        listaLugares.getSelectionModel().selectedItemProperty()
                .addListener((observavel, antigo, novo) -> atualizarValor());
        SeletorData.configurar(campoEntrada, 0, this::aoMudarDatas);  // entrada: a partir de hoje
        SeletorData.configurar(campoSaida, 1, this::aoMudarDatas);    // saída: a partir de amanhã
        paginador = new PaginadorClientes(clientesController, listaClientes, botaoAnterior, labelPagina,
                botaoSeguinte, CLIENTES_POR_PAGINA, mensagem -> mostrar(mensagem, COR_ERRO));
        campoPesquisaCliente.textProperty().addListener((observavel, antigo, novo) -> paginador.pesquisar(novo));
        campoTipo.setOnAction(evento -> limparQuartos());
        listaQuartos.getSelectionModel().selectedItemProperty()
                .addListener((observavel, antigo, novo) -> atualizarValor());
        paginador.pesquisar(campoPesquisaCliente.getText());
        configurarExtras();
    }

    /** Chamado pelo botão "Ver quartos disponíveis". */
    @FXML
    private void onVerQuartos() {
        Optional<LocalDate> entrada = SeletorData.ler(campoEntrada);
        Optional<LocalDate> saida = SeletorData.ler(campoSaida);
        if (entrada.isEmpty() || saida.isEmpty()) {
            mostrar(MENSAGEM_DATAS, COR_ERRO);
            return;
        }
        TipoQuarto tipo = campoTipo.getValue();
        mostrar("A consultar os quartos...", COR_NEUTRA);
        SegundoPlano.executar("Quartos disponíveis (reserva)",
                () -> controller.consultarQuartosDisponiveis(tipo, entrada.get(), saida.get()),
                disponiveis -> {
                    listaQuartos.setItems(FXCollections.observableArrayList(disponiveis));
                    if (disponiveis.isEmpty()) {
                        mostrar("Não há quartos disponíveis nesse período.", COR_ERRO);
                    } else {
                        mostrar(disponiveis.size() + " quarto(s) disponível(eis). Escolha um na lista.", COR_NEUTRA);
                    }
                },
                erro -> mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                        ? erro.getMessage()
                        : "Não foi possível consultar os quartos: " + erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Ver lugares": mostra todos os lugares com o estado no período da reserva. */
    @FXML
    private void onVerLugares() {
        Optional<LocalDate> entrada = SeletorData.ler(campoEntrada);
        Optional<LocalDate> saida = SeletorData.ler(campoSaida);
        if (entrada.isEmpty() || saida.isEmpty()) {
            mostrarEstacionamento(MENSAGEM_DATAS, COR_ERRO);
            return;
        }
        mostrarEstacionamento("A consultar os lugares...", COR_NEUTRA);
        SegundoPlano.executar("Lugares de estacionamento",
                () -> controller.consultarLugares(entrada.get(), saida.get()),
                lugares -> {
                    // Entretanto as datas podem ter mudado: esses lugares já não servem.
                    if (!entrada.equals(SeletorData.ler(campoEntrada)) || !saida.equals(SeletorData.ler(campoSaida))) {
                        return;
                    }
                    listaLugares.setItems(FXCollections.observableArrayList(lugares));
                    long livres = lugares.stream().filter(LugarDisponivel::livre).count();
                    mostrarEstacionamento(livres + " lugar(es) livre(s) de " + lugares.size()
                            + ". Escolha um e indique a matrícula.", COR_NEUTRA);
                },
                erro -> mostrarEstacionamento(erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Sem estacionamento": a reserva fica sem lugar. */
    @FXML
    private void onSemEstacionamento() {
        limparLugares();
    }

    /** Chamado pelo botão "Criar reserva". */
    @FXML
    private void onCriar() {
        Cliente cliente = listaClientes.getSelectionModel().getSelectedItem();
        Quarto quarto = listaQuartos.getSelectionModel().getSelectedItem();
        if (cliente == null) {
            mostrar("Escolha um cliente na lista.", COR_ERRO);
            return;
        }
        Optional<LocalDate> entrada = SeletorData.ler(campoEntrada);
        Optional<LocalDate> saida = SeletorData.ler(campoSaida);
        if (entrada.isEmpty() || saida.isEmpty()) {
            mostrar(MENSAGEM_DATAS, COR_ERRO);
            return;
        }
        if (quarto == null) {
            mostrar("Escolha um quarto disponível. Use primeiro \"Ver quartos disponíveis\".", COR_ERRO);
            return;
        }
        PedidoEstacionamento estacionamento = null;
        Lugar lugar = lugarEscolhido();
        if (lugar != null) {
            try {
                estacionamento = new PedidoEstacionamento(lugar.codigo(), campoMatricula.getText());
            } catch (IllegalArgumentException e) {
                mostrar(e.getMessage(), COR_ERRO);
                return;
            }
        } else if (Utils.estaPreenchido(campoMatricula.getText())) {
            mostrar("Indicou uma matrícula, mas não escolheu o lugar. Escolha um lugar ou use "
                    + "\"Sem estacionamento\".", COR_ERRO);
            return;
        }
        PedidoEstacionamento pedido = estacionamento;
        mostrarQr(null);
        // Cópias das listas: a gravação corre noutra thread.
        List<ConsumoServico> servicos = List.copyOf(servicosEscolhidos);
        List<ProdutoReserva> produtos = List.copyOf(produtosEscolhidos);
        mostrar("A criar a reserva...", COR_NEUTRA);
        SegundoPlano.gravar(labelMensagem, "Criar reserva",
                () -> controller.criarReserva(cliente, quarto, entrada.get(), saida.get(), servicos, produtos, pedido),
                criada -> {
                    Reserva reserva = criada.reserva();
                    mostrar("Reserva n.º " + reserva.getId() + " criada: " + cliente.getNome() + ", " + quarto + ", de "
                            + entrada.get().format(FORMATO_DATA) + " a " + saida.get().format(FORMATO_DATA)
                            + ". Total estimado: " + Utils.formatarPreco(reserva.calcularTotal())
                            + ". Estado: " + descreverEstado(reserva.getEstado()) + "."
                            + (pedido != null && criada.aviso() == null ? " Lugar de estacionamento: " + pedido.lugar() + "." : "")
                            + (criada.aviso() == null ? "" : "\nAtenção: " + criada.aviso()),
                            criada.aviso() == null ? COR_SUCESSO : COR_ERRO);
                    mostrarQr(criada.qr());
                    limparQuartos();
                    limparLugares();
                    limparExtras();
                    carregarExtrasDisponiveis();   // o stock disponível dos produtos usados já baixou
                },
                erro -> mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                        ? erro.getMessage()
                        : "Não foi possível criar a reserva: " + erro.getMessage(), COR_ERRO));
    }

    /** Chamado pelo botão "Limpar": apaga as datas, o tipo, a pesquisa e a escolha de quarto. */
    @FXML
    private void onLimpar() {
        SeletorData.limpar(campoEntrada);
        SeletorData.limpar(campoSaida);
        campoTipo.setValue(null);
        campoPesquisaCliente.clear();
        paginador.pesquisar("");
        limparQuartos();
        limparExtras();
        limparLugares();
        mostrarQr(null);
        mostrar("", COR_NEUTRA);
    }

    /** Chamado pelo botão "Adicionar" da linha "Serviço ou extra". */
    @FXML
    private void onAdicionarServico() {
        Servico servico = campoServico.getValue();
        if (servico == null) {
            mostrar("Escolha um serviço ou extra.", COR_ERRO);
            return;
        }
        Optional<Integer> quantidade = Utils.converterInteiro(campoQuantidadeServico.getText(), 1, QUANTIDADE_MAXIMA);
        if (quantidade.isEmpty()) {
            mostrar("Quantidade inválida. Indique um número inteiro entre 1 e " + QUANTIDADE_MAXIMA + ".", COR_ERRO);
            return;
        }
        // Se o serviço já estava na lista, fica só com a quantidade nova.
        servicosEscolhidos.removeIf(linha -> linha.getServico().getId() == servico.getId());
        servicosEscolhidos.add(new ConsumoServico(servico, quantidade.get(), LocalDate.now()));
        campoQuantidadeServico.clear();
        mostrar("", COR_NEUTRA);
        atualizarExtras();
    }

    /** Chamado pelo botão "Adicionar" da linha "Produto do stock". */
    @FXML
    private void onAdicionarProduto() {
        Artigo artigo = campoProduto.getValue();
        if (artigo == null) {
            mostrar("Escolha um produto.", COR_ERRO);
            return;
        }
        int disponivel = artigo.getQuantidadeDisponivel();
        Optional<Integer> quantidade = Utils.converterInteiro(campoQuantidadeProduto.getText(), 1, disponivel);
        if (quantidade.isEmpty()) {
            mostrar("Quantidade inválida. Indique um número inteiro entre 1 e " + disponivel
                    + " (stock disponível de " + artigo.getNome() + ").", COR_ERRO);
            return;
        }
        // Se o produto já estava na lista, fica só com a quantidade nova.
        produtosEscolhidos.removeIf(linha -> linha.getArtigo().getId() == artigo.getId());
        produtosEscolhidos.add(new ProdutoReserva(artigo, quantidade.get()));
        campoQuantidadeProduto.clear();
        mostrar("", COR_NEUTRA);
        atualizarExtras();
    }

    /** Chamado pelo botão "Remover linha selecionada": tira o serviço ou o produto escolhido na lista. */
    @FXML
    private void onRemoverExtra() {
        int indice = listaExtras.getSelectionModel().getSelectedIndex();
        if (indice < 0) {
            mostrar("Escolha na lista a linha a remover.", COR_ERRO);
            return;
        }
        // A lista mostra primeiro os serviços e depois os produtos.
        if (indice < servicosEscolhidos.size()) {
            servicosEscolhidos.remove(indice);
        } else {
            produtosEscolhidos.remove(indice - servicosEscolhidos.size());
        }
        mostrar("", COR_NEUTRA);
        atualizarExtras();
    }

    /** Chamado pelo botão "Anterior" da lista de clientes. */
    @FXML
    private void onPaginaAnterior() {
        paginador.anterior();
    }

    /** Chamado pelo botão "Seguinte" da lista de clientes. */
    @FXML
    private void onPaginaSeguinte() {
        paginador.seguinte();
    }

    /** Chamado pelo botão "Voltar ao menu". */
    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    /** Com outras datas, os quartos e os lugares mostrados deixam de servir. */
    private void aoMudarDatas() {
        limparQuartos();
        listaLugares.setItems(FXCollections.observableArrayList());
        mostrarEstacionamento("", COR_NEUTRA);
    }

    private void limparLugares() {
        listaLugares.setItems(FXCollections.observableArrayList());
        campoMatricula.clear();
        mostrarEstacionamento("", COR_NEUTRA);
        atualizarValor();
    }

    /** @return o lugar livre escolhido, ou {@code null} sem estacionamento */
    private Lugar lugarEscolhido() {
        LugarDisponivel escolhido = listaLugares.getSelectionModel().getSelectedItem();
        return escolhido == null || !escolhido.livre() ? null : escolhido.lugar();
    }

    private void mostrarEstacionamento(String texto, String estilo) {
        labelEstacionamento.setText(texto);
        labelEstacionamento.setStyle(estilo);
    }

    /** Mostra o código QR do ticket criado, ou esconde o painel se for {@code null}. */
    private void mostrarQr(byte[] qr) {
        imagemQr.setImage(qr == null ? null : new Image(new ByteArrayInputStream(qr)));
        painelQr.setVisible(qr != null);
        painelQr.setManaged(qr != null);
    }

    private void limparQuartos() {
        listaQuartos.setItems(FXCollections.observableArrayList());
        labelValor.setText("");
    }

    /** Prepara as listas de serviços, extras e produtos que se podem juntar à reserva. */
    private void configurarExtras() {
        campoServico.setConverter(new StringConverter<Servico>() {
            @Override
            public String toString(Servico servico) {
                return servico == null ? "" : descrever(servico);
            }

            @Override
            public Servico fromString(String texto) {
                return null;
            }
        });
        campoProduto.setConverter(new StringConverter<Artigo>() {
            @Override
            public String toString(Artigo artigo) {
                return artigo == null ? "" : descrever(artigo);
            }

            @Override
            public Artigo fromString(String texto) {
                return null;
            }
        });
        carregarExtrasDisponiveis();
    }

    /** Lê, em segundo plano, os serviços e extras ativos e os produtos com stock disponível. */
    private void carregarExtrasDisponiveis() {
        SegundoPlano.executar("Serviços disponíveis", controller::consultarServicosDisponiveis,
                servicos -> campoServico.setItems(FXCollections.observableArrayList(servicos)),
                erro -> mostrar("Não foi possível ler os serviços e os produtos: " + erro.getMessage(), COR_ERRO));
        SegundoPlano.executar("Produtos disponíveis", controller::consultarProdutosDisponiveis,
                produtos -> campoProduto.setItems(FXCollections.observableArrayList(produtos)),
                erro -> mostrar("Não foi possível ler os serviços e os produtos: " + erro.getMessage(), COR_ERRO));
    }

    private void limparExtras() {
        servicosEscolhidos.clear();
        produtosEscolhidos.clear();
        campoServico.setValue(null);
        campoProduto.setValue(null);
        campoQuantidadeServico.clear();
        campoQuantidadeProduto.clear();
        atualizarExtras();
    }

    /** Mostra as linhas escolhidas (primeiro os serviços, depois os produtos) e atualiza o valor. */
    private void atualizarExtras() {
        List<String> linhas = new ArrayList<>();
        for (ConsumoServico linha : servicosEscolhidos) {
            linhas.add(linha.getQuantidade() + " x " + descrever(linha.getServico()));
        }
        for (ProdutoReserva linha : produtosEscolhidos) {
            linhas.add(linha.getQuantidade() + " x " + linha.getArtigo().getNome() + "  |  Produto do stock");
        }
        listaExtras.setItems(FXCollections.observableArrayList(linhas));
        atualizarValor();
    }

    /**
     * Mostra o valor total estimado (quarto, vista e serviços e extras escolhidos), se o quarto e as
     * datas já estiverem escolhidos. A conta é feita pelo model, através do controller.
     */
    private void atualizarValor() {
        Quarto quarto = listaQuartos.getSelectionModel().getSelectedItem();
        Optional<LocalDate> entrada = SeletorData.ler(campoEntrada);
        Optional<LocalDate> saida = SeletorData.ler(campoSaida);
        if (quarto == null || entrada.isEmpty() || saida.isEmpty()) {
            labelValor.setText("");
            return;
        }
        try {
            Lugar lugar = lugarEscolhido();
            BigDecimal total = controller.estimarValor(quarto, entrada.get(), saida.get(), servicosEscolhidos, lugar);
            long noites = ChronoUnit.DAYS.between(entrada.get(), saida.get());
            String extras = (servicosEscolhidos.isEmpty() ? "" : " + serviços e extras")
                    + (lugar == null ? "" : " + estacionamento " + noites + " x " + Utils.formatarPreco(lugar.preco()));
            labelValor.setText("Valor total estimado: " + Utils.formatarPreco(total) + "  (" + noites
                    + " noite(s) x " + Utils.formatarPreco(quarto.precoNoite()) + extras + ")");
        } catch (IllegalArgumentException e) {
            labelValor.setText("");
        }
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }

    private static String descrever(Quarto quarto) {
        return quarto + "  |  " + quarto.getVista().getNome() + "  |  "
                + Utils.formatarPreco(quarto.precoNoite()) + " por noite";
    }

    private static String descrever(LugarDisponivel disponivel) {
        Lugar lugar = disponivel.lugar();
        return lugar.codigo() + "  |  " + (lugar.interior() ? "Interior" : "Exterior") + "  |  "
                + Utils.formatarPreco(lugar.preco()) + " por noite  |  " + (disponivel.livre() ? "Livre" : "Ocupado");
    }

    private static String descrever(Servico servico) {
        return servico.getNome() + "  |  " + Utils.formatarPreco(servico.getValor()) + " "
                + servico.getCobranca().getNome().toLowerCase();
    }

    private static String descrever(Artigo artigo) {
        return artigo.getNome() + "  |  disponível: " + artigo.getQuantidadeDisponivel() + " " + artigo.getUnidade();
    }

    private static String descreverEstado(EstadoReserva estado) {
        return switch (estado) {
            case PENDENTE -> "Reservado (pendente de check-in)";
            case CHECK_IN -> "Check-in efetuado";
            case CHECK_OUT -> "Check-out efetuado";
            case CANCELADA -> "Cancelada";
        };
    }
}
