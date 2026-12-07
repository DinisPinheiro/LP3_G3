package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoServicosController;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.Utils.Utils;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * ViewController do ecrã de serviços e extras ({@code GestaoServicosView.fxml}).
 * <p>
 * O gestor escolhe um item na lista para o editar (incluindo o preço, a forma de cobrança e o estado
 * ativo) ou carrega em "Novo". O rececionista só vê a lista (o formulário fica escondido). Só lê os campos e mostra
 * mensagens; as regras e as permissões estão no {@link GestaoServicosController}.
 * <p>
 * S7-01: o gestor pode escolher o produto do stock que o serviço gasta (ex.: bebidas) e a quantidade
 * por unidade; "Sem produto" desliga o serviço do stock.
 * <p>
 * O gestor pode ainda escolher o local do hotel a que o serviço dá acesso na picagem de cartões (ex.: o campo
 * de padel); "Sem local" desliga o serviço de qualquer local. Em alternativa, "Aparece na picagem de cartões"
 * cria um local novo com o nome do serviço, no piso escolhido; fica marcada por omissão nos serviços novos
 * (não nos extras). Os locais também se criam em {@code GestaoLocaisView.fxml}.
 * <p>
 * S7-05: as leituras e as gravações correm em segundo plano, para o ecrã não bloquear numa rede lenta.
 */
public class GestaoServicosViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";

    private final GestaoServicosController controller;
    /** Item aberto para edição; {@code null} quando se está a criar um item novo. */
    private Servico servicoSelecionado;

    @FXML
    private Label labelTitulo;
    @FXML
    private ListView<Servico> listaServicos;
    @FXML
    private Label labelMensagem;
    @FXML
    private VBox painelFormulario;
    @FXML
    private Label labelModo;
    @FXML
    private ComboBox<TipoServico> campoTipo;
    @FXML
    private TextField campoNome;
    @FXML
    private TextField campoCategoria;
    @FXML
    private TextField campoDescricao;
    @FXML
    private TextField campoPreco;
    @FXML
    private ComboBox<TipoCobranca> campoCobranca;
    @FXML
    private CheckBox campoAtivo;
    @FXML
    private ComboBox<Artigo> campoProduto;
    @FXML
    private TextField campoQuantidadeProduto;
    @FXML
    private ComboBox<LocalHotel> campoLocal;
    @FXML
    private CheckBox campoCriarLocal;
    @FXML
    private ComboBox<Integer> campoPisoLocal;

    /**
     * @param controller controller que configura os serviços e extras
     */
    public GestaoServicosViewController(GestaoServicosController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        boolean configura = controller.podeConfigurar();
        painelFormulario.setVisible(configura);
        painelFormulario.setManaged(configura);
        labelTitulo.setText(configura ? "Serviços e extras" : "Serviços e extras (consulta)");

        listaServicos.setCellFactory(lista -> new ListCell<Servico>() {
            @Override
            protected void updateItem(Servico servico, boolean vazio) {
                super.updateItem(servico, vazio);
                setText(vazio || servico == null ? null : descrever(servico));
            }
        });
        atualizarLista(() -> { });
        if (configura) {
            configurarTipos();
            configurarProdutos();
            configurarLocais();
            listaServicos.getSelectionModel().selectedItemProperty().addListener((observavel, antigo, novo) -> {
                if (novo != null) {
                    labelMensagem.setText("");
                    carregarNoFormulario(novo);
                }
            });
            limparFormulario();
        }
    }

    /** Chamado pelo botão "Novo". */
    @FXML
    private void onNovo() {
        limparFormulario();
        labelMensagem.setText("");
    }

    /** Chamado pelo botão "Guardar": cria o item novo ou grava as alterações do item aberto. */
    @FXML
    private void onGuardar() {
        Optional<BigDecimal> preco = Utils.converterDecimal(campoPreco.getText());
        if (preco.isEmpty()) {
            mostrar("Preço inválido. Use um número, por exemplo 8,50.", COR_ERRO);
            return;
        }
        Artigo produto = campoProduto.getValue();
        Integer idProduto = produto == null ? null : produto.getId();
        int quantidadeProduto = 0;
        if (produto != null) {
            try {
                quantidadeProduto = Integer.parseInt(campoQuantidadeProduto.getText().trim());
            } catch (NumberFormatException e) {
                mostrar("Quantidade do produto inválida. Use um número inteiro, por exemplo 1.", COR_ERRO);
                return;
            }
        }
        // Os campos são lidos aqui, na thread do JavaFX; só a gravação corre em segundo plano.
        LocalHotel local = campoLocal.getValue();
        String codigoLocal = local == null ? null : local.getCodigo();
        // Sem local escolhido, "Aparece na picagem" cria um local com o nome do serviço.
        Integer pisoLocalNovo = local == null && campoCriarLocal.isSelected() ? campoPisoLocal.getValue() : null;
        if (local == null && campoCriarLocal.isSelected() && pisoLocalNovo == null) {
            mostrar("Escolha o piso do local que vai aparecer na picagem de cartões.", COR_ERRO);
            return;
        }
        TipoServico tipo = campoTipo.getValue();
        String nome = campoNome.getText();
        String categoria = campoCategoria.getText();
        String descricao = campoDescricao.getText();
        TipoCobranca cobranca = campoCobranca.getValue();
        boolean ativo = campoAtivo.isSelected();
        int quantidade = quantidadeProduto;
        if (servicoSelecionado == null) {
            SegundoPlano.gravar(labelMensagem, "Criar serviço",
                    () -> controller.criarServico(tipo, nome, categoria, descricao, preco.get(), cobranca,
                            idProduto, quantidade, codigoLocal, pisoLocalNovo),
                    criado -> {
                        // O local novo (se houve) tem de aparecer também na lista de locais do formulário.
                        carregarLocais();
                        atualizarLista(() -> {
                            selecionarPorId(criado.getId());
                            mostrar("'" + criado.getNome() + "' criado. " + onde(criado), COR_SUCESSO);
                        });
                    },
                    this::mostrarErroAoGuardar);
        } else {
            int id = servicoSelecionado.getId();
            SegundoPlano.gravar(labelMensagem, "Guardar serviço",
                    () -> {
                        controller.editarServico(id, tipo, nome, categoria, descricao, preco.get(), cobranca, ativo,
                                idProduto, quantidade, codigoLocal, pisoLocalNovo);
                        return null;
                    },
                    semResultado -> {
                        carregarLocais();
                        atualizarLista(() -> {
                            selecionarPorId(id);
                            Servico guardado = listaServicos.getSelectionModel().getSelectedItem();
                            mostrar("'" + nome.trim() + "' guardado. " + (guardado == null ? "" : onde(guardado)),
                                    COR_SUCESSO);
                        });
                    },
                    this::mostrarErroAoGuardar);
        }
    }

    /** Diz ao gestor se o serviço aparece na picagem de cartões e em que local. */
    private static String onde(Servico servico) {
        return servico.temLocal()
                ? "Aparece na picagem de cartões como \"" + servico.getLocal().getNome()
                  + "\"; o cartão só abre se o serviço estiver na reserva."
                : "Não tem local, por isso não aparece na picagem de cartões.";
    }

    private void mostrarErroAoGuardar(RuntimeException erro) {
        mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                ? erro.getMessage()
                : "Não foi possível guardar: " + erro.getMessage(), COR_ERRO);
    }

    /** Chamado pelo botão "Sem produto": o serviço deixa de gastar produtos do stock. */
    @FXML
    private void onSemProduto() {
        campoProduto.setValue(null);
        campoQuantidadeProduto.clear();
    }

    /** Chamado pelo botão "Sem local": o serviço deixa de dar acesso a um local na picagem de cartões. */
    @FXML
    private void onSemLocal() {
        campoLocal.setValue(null);
    }

    /** Chamado pelo botão "Voltar ao menu". */
    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    private void configurarTipos() {
        campoTipo.setItems(FXCollections.observableArrayList(TipoServico.values()));
        campoTipo.setConverter(new StringConverter<TipoServico>() {
            @Override
            public String toString(TipoServico tipo) {
                return tipo == null ? "" : tipo.getNome();
            }

            @Override
            public TipoServico fromString(String texto) {
                return null;
            }
        });
        campoCobranca.setItems(FXCollections.observableArrayList(TipoCobranca.values()));
        campoCobranca.setConverter(new StringConverter<TipoCobranca>() {
            @Override
            public String toString(TipoCobranca cobranca) {
                return cobranca == null ? "" : cobranca.getNome();
            }

            @Override
            public TipoCobranca fromString(String texto) {
                return null;
            }
        });
    }

    private void configurarProdutos() {
        SegundoPlano.executar("Produtos do stock (serviços)", controller::consultarProdutosStock,
                produtos -> {
                    campoProduto.setItems(FXCollections.observableArrayList(produtos));
                    // Se já havia um serviço aberto, volta a escolher o seu produto na lista nova.
                    if (servicoSelecionado != null) {
                        selecionarProduto(servicoSelecionado.getProduto());
                    }
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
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
    }

    private void configurarLocais() {
        java.util.List<Integer> pisos = new java.util.ArrayList<>();
        for (int piso = com.hotel4you.hotel4you.Utils.Constantes.PISO_MIN;
             piso <= com.hotel4you.hotel4you.Utils.Constantes.PISO_MAX; piso++) {
            pisos.add(piso);
        }
        campoPisoLocal.setItems(FXCollections.observableArrayList(pisos));
        campoPisoLocal.setConverter(new StringConverter<Integer>() {
            @Override
            public String toString(Integer piso) {
                return piso == null ? "" : "Piso " + piso;
            }

            @Override
            public Integer fromString(String texto) {
                return null;
            }
        });
        // Com um local escolhido na lista não há local novo para criar.
        campoLocal.valueProperty().addListener((observavel, antigo, novo) -> atualizarCriarLocal());
        campoCriarLocal.selectedProperty().addListener((observavel, antigo, novo) -> atualizarCriarLocal());
        campoLocal.setConverter(new StringConverter<LocalHotel>() {
            @Override
            public String toString(LocalHotel local) {
                return local == null ? "" : local.getNome();
            }

            @Override
            public LocalHotel fromString(String texto) {
                return null;
            }
        });
        // Um serviço (não um extra) sem local aparece na picagem de cartões por omissão.
        campoTipo.valueProperty().addListener((observavel, antigo, tipo) -> {
            boolean semLocal = campoLocal.getValue() == null
                    && (servicoSelecionado == null || !servicoSelecionado.temLocal());
            if (semLocal) {
                campoCriarLocal.setSelected(tipo == TipoServico.SERVICO);
            }
        });
        carregarLocais();
    }

    /** Lê os locais do hotel em segundo plano e põe-nos na lista de escolha do formulário. */
    private void carregarLocais() {
        SegundoPlano.executar("Locais do hotel (serviços)", controller::consultarLocais,
                locais -> {
                    campoLocal.setItems(FXCollections.observableArrayList(locais));
                    // Se já havia um serviço aberto, volta a escolher o seu local na lista nova.
                    if (servicoSelecionado != null) {
                        selecionarLocal(servicoSelecionado.getLocal());
                    }
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    /** O piso e a opção "Aparece na picagem" só valem quando não há um local escolhido na lista. */
    private void atualizarCriarLocal() {
        boolean semLocal = campoLocal.getValue() == null;
        campoCriarLocal.setDisable(!semLocal);
        if (!semLocal) {
            campoCriarLocal.setSelected(false);
        }
        campoPisoLocal.setDisable(!semLocal || !campoCriarLocal.isSelected());
        if (campoPisoLocal.isDisabled()) {
            campoPisoLocal.setValue(null);
        } else if (campoPisoLocal.getValue() == null) {
            campoPisoLocal.setValue(1);
        }
    }

    /** Escolhe na lista o local com o mesmo código (os objetos vêm de leituras diferentes). */
    private void selecionarLocal(LocalHotel local) {
        campoLocal.setValue(null);
        if (local == null) {
            return;
        }
        for (LocalHotel item : campoLocal.getItems()) {
            if (item.getCodigo().equals(local.getCodigo())) {
                campoLocal.setValue(item);
                return;
            }
        }
    }

    /** Escolhe na lista o produto com o mesmo id (os objetos vêm de leituras diferentes). */
    private void selecionarProduto(Artigo produto) {
        campoProduto.setValue(null);
        if (produto == null) {
            return;
        }
        for (Artigo artigo : campoProduto.getItems()) {
            if (artigo.getId() == produto.getId()) {
                campoProduto.setValue(artigo);
                return;
            }
        }
    }

    /** Volta a ler a lista em segundo plano e depois corre {@code depois}. */
    private void atualizarLista(Runnable depois) {
        SegundoPlano.executar("Lista de serviços", controller::consultarServicos,
                servicos -> {
                    listaServicos.setItems(FXCollections.observableArrayList(servicos));
                    depois.run();
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    private void selecionarPorId(int id) {
        for (Servico servico : listaServicos.getItems()) {
            if (servico.getId() == id) {
                listaServicos.getSelectionModel().select(servico);
                return;
            }
        }
    }

    private void limparFormulario() {
        servicoSelecionado = null;
        listaServicos.getSelectionModel().clearSelection();
        campoTipo.setValue(null);
        campoNome.clear();
        campoCategoria.clear();
        campoDescricao.clear();
        campoPreco.clear();
        campoCobranca.setValue(TipoCobranca.POR_UNIDADE);
        campoAtivo.setSelected(true);
        campoAtivo.setDisable(true);
        campoProduto.setValue(null);
        campoQuantidadeProduto.clear();
        campoLocal.setValue(null);
        campoCriarLocal.setSelected(false);
        atualizarCriarLocal();
        labelModo.setText("Novo serviço ou extra");
    }

    private void carregarNoFormulario(Servico servico) {
        servicoSelecionado = servico;
        campoTipo.setValue(servico.getTipo());
        campoNome.setText(servico.getNome());
        campoCategoria.setText(servico.getCategoria());
        campoDescricao.setText(servico.getDescricao());
        campoPreco.setText(servico.getValor().toPlainString().replace('.', ','));
        campoCobranca.setValue(servico.getCobranca());
        campoAtivo.setSelected(servico.isAtivo());
        campoAtivo.setDisable(false);
        selecionarProduto(servico.getProduto());
        campoQuantidadeProduto.setText(servico.temProduto() ? String.valueOf(servico.getQuantidadeProduto()) : "");
        selecionarLocal(servico.getLocal());
        campoCriarLocal.setSelected(!servico.temLocal() && servico.getTipo() == TipoServico.SERVICO);
        atualizarCriarLocal();
        labelModo.setText("A editar: " + servico.getNome());
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }

    private static String descrever(Servico servico) {
        String categoria = servico.getCategoria().isBlank() ? "" : "  |  " + servico.getCategoria();
        String estado = servico.isAtivo() ? "" : "  |  Inativo";
        String descricao = servico.getDescricao().isBlank() ? "" : "\n" + servico.getDescricao();
        String produto = servico.temProduto() ? "\nStock: " + servico.getQuantidadeProduto() + " "
                                                + servico.getProduto().getUnidade() + " de " + servico.getProduto().getNome() + " por unidade" : "";
        String local = servico.temLocal() ? "\nLocal de picagem: " + servico.getLocal().getNome() : "";
        return servico.getNome() + "  |  " + servico.getTipo().getNome() + categoria + "\n"
                + Utils.formatarPreco(servico.getValor()) + " " + servico.getCobranca().getNome().toLowerCase()
                + estado + descricao + produto + local;
    }
}