package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoLocaisController;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Utils.Constantes;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;

/**
 * ViewController da janela de configuração de locais ({@code GestaoLocaisView.fxml}).
 * <p>
 * O gestor vê os locais do hotel onde se pica o cartão, escolhe um para o editar (nome, piso e se exige um
 * serviço na reserva) ou carrega em "Novo" para criar outro (por exemplo, o campo de padel). O código do local
 * é gerado a partir do nome e não se altera. Só lê os campos e mostra mensagens; as regras e a permissão
 * estão no {@link GestaoLocaisController}. As leituras e as gravações correm em segundo plano.
 */
public class GestaoLocaisViewController {

    private static final String COR_ERRO = "-fx-text-fill: #b03a2e;";
    private static final String COR_SUCESSO = "-fx-text-fill: #1e8449;";

    private final GestaoLocaisController controller;
    /** Local aberto para edição; {@code null} quando se está a criar um local novo. */
    private LocalHotel localSelecionado;

    @FXML
    private ListView<LocalHotel> listaLocais;
    @FXML
    private Label labelMensagem;
    @FXML
    private Label labelModo;
    @FXML
    private Label labelCodigo;
    @FXML
    private TextField campoNome;
    @FXML
    private ComboBox<Integer> campoPiso;
    @FXML
    private CheckBox campoExigeServico;
    @FXML
    private Button botaoRemover;

    /**
     * @param controller controller que configura os locais do hotel
     */
    public GestaoLocaisViewController(GestaoLocaisController controller) {
        this.controller = controller;
    }

    /** Chamado pelo JavaFX depois de os campos {@code @FXML} serem preenchidos. */
    @FXML
    private void initialize() {
        List<Integer> pisos = new ArrayList<>();
        for (int piso = Constantes.PISO_MIN; piso <= Constantes.PISO_MAX; piso++) {
            pisos.add(piso);
        }
        campoPiso.setItems(FXCollections.observableArrayList(pisos));
        campoPiso.setConverter(new StringConverter<Integer>() {
            @Override
            public String toString(Integer piso) {
                return piso == null ? "" : "Piso " + piso;
            }

            @Override
            public Integer fromString(String texto) {
                return null;
            }
        });

        listaLocais.setCellFactory(lista -> new ListCell<LocalHotel>() {
            @Override
            protected void updateItem(LocalHotel local, boolean vazio) {
                super.updateItem(local, vazio);
                setText(vazio || local == null ? null : descrever(local));
            }
        });
        listaLocais.getSelectionModel().selectedItemProperty().addListener((observavel, antigo, novo) -> {
            if (novo != null) {
                labelMensagem.setText("");
                carregarNoFormulario(novo);
            }
        });

        atualizarLista(() -> { });
        limparFormulario();
    }

    /** Chamado pelo botão "Novo". */
    @FXML
    private void onNovo() {
        limparFormulario();
        labelMensagem.setText("");
    }

    /** Chamado pelo botão "Guardar": cria o local novo ou grava as alterações do local aberto. */
    @FXML
    private void onGuardar() {
        // Os campos são lidos aqui, na thread do JavaFX; só a gravação corre em segundo plano.
        String nome = campoNome.getText();
        Integer piso = campoPiso.getValue();
        boolean exigeServico = campoExigeServico.isSelected();
        if (localSelecionado == null) {
            SegundoPlano.gravar(labelMensagem, "Criar local",
                    () -> controller.criarLocal(nome, piso, exigeServico),
                    criado -> atualizarLista(() -> {
                        selecionarPorCodigo(criado.getCodigo());
                        mostrar("'" + criado.getNome() + "' criado. Ligue-o a um serviço em \"Serviços e extras\".",
                                COR_SUCESSO);
                    }),
                    this::mostrarErro);
        } else {
            String codigo = localSelecionado.getCodigo();
            SegundoPlano.gravar(labelMensagem, "Guardar local",
                    () -> {
                        controller.editarLocal(codigo, nome, piso, exigeServico);
                        return null;
                    },
                    semResultado -> atualizarLista(() -> {
                        selecionarPorCodigo(codigo);
                        mostrar("'" + nome.trim() + "' guardado.", COR_SUCESSO);
                    }),
                    this::mostrarErro);
        }
    }

    /** Chamado pelo botão "Remover": só funciona num local criado pelo gestor que ainda não foi usado. */
    @FXML
    private void onRemover() {
        if (localSelecionado == null) {
            mostrar("Escolha um local para remover.", COR_ERRO);
            return;
        }
        String codigo = localSelecionado.getCodigo();
        String nome = localSelecionado.getNome();
        SegundoPlano.gravar(labelMensagem, "Remover local",
                () -> {
                    controller.removerLocal(codigo);
                    return null;
                },
                semResultado -> atualizarLista(() -> {
                    limparFormulario();
                    mostrar("'" + nome + "' removido.", COR_SUCESSO);
                }),
                this::mostrarErro);
    }

    /** Chamado pelo botão "Voltar ao menu". */
    @FXML
    private void onVoltar() {
        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
    }

    private void mostrarErro(RuntimeException erro) {
        mostrar(erro instanceof IllegalArgumentException || erro instanceof SecurityException
                ? erro.getMessage()
                : "Não foi possível concluir: " + erro.getMessage(), COR_ERRO);
    }

    /** Volta a ler a lista em segundo plano e depois corre {@code depois}. */
    private void atualizarLista(Runnable depois) {
        SegundoPlano.executar("Lista de locais", controller::consultarLocais,
                locais -> {
                    listaLocais.setItems(FXCollections.observableArrayList(locais));
                    depois.run();
                },
                erro -> mostrar(erro.getMessage(), COR_ERRO));
    }

    private void selecionarPorCodigo(String codigo) {
        for (LocalHotel local : listaLocais.getItems()) {
            if (local.getCodigo().equals(codigo)) {
                listaLocais.getSelectionModel().select(local);
                return;
            }
        }
    }

    private void limparFormulario() {
        localSelecionado = null;
        listaLocais.getSelectionModel().clearSelection();
        campoNome.clear();
        campoPiso.setValue(null);
        campoPiso.setDisable(false);
        campoExigeServico.setSelected(true);
        campoExigeServico.setDisable(false);
        labelCodigo.setText("(gerado a partir do nome)");
        botaoRemover.setDisable(true);
        labelModo.setText("Novo local");
    }

    private void carregarNoFormulario(LocalHotel local) {
        localSelecionado = local;
        campoNome.setText(local.getNome());
        campoPiso.setValue(local.getPiso());
        // O quarto não tem piso próprio nem exige serviço: o cartão abre-o pela reserva.
        campoPiso.setDisable(local.isQuarto());
        campoExigeServico.setSelected(local.isExigeServico());
        campoExigeServico.setDisable(local.isQuarto());
        labelCodigo.setText(local.getCodigo());
        botaoRemover.setDisable(controller.isLocalBase(local.getCodigo()));
        labelModo.setText("A editar: " + local.getNome());
    }

    private void mostrar(String texto, String estilo) {
        labelMensagem.setText(texto);
        labelMensagem.setStyle(estilo);
    }

    private static String descrever(LocalHotel local) {
        String piso = local.isQuarto() ? "piso do quarto" : "piso " + local.getPiso();
        String servico = local.isExigeServico() ? "  |  só com serviço na reserva" : "";
        return local.getNome() + "  |  " + piso + servico;
    }
}
