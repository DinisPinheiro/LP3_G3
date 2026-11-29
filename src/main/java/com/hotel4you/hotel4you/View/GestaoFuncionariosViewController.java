package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.AcessoDadosException;
import com.hotel4you.hotel4you.Controller.GestaoFuncionariosController;
import com.hotel4you.hotel4you.Controller.GestaoFuncionariosController.FuncionarioComCartao;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.List;

/**
 * Controla o ecrã de gestão de funcionários.
 * <p>
 * S7-05: a lista, a criação e a desativação correm em segundo plano, para o ecrã não bloquear numa rede lenta.
 */
public class GestaoFuncionariosViewController {

    private final GestaoFuncionariosController controller;

    @FXML
    private TextField campoNome;

    @FXML
    private TextField campoUsername;

    @FXML
    private PasswordField campoPassword;

    @FXML
    private ComboBox<Perfil> campoPerfil;

    @FXML
    private ListView<FuncionarioComCartao> listaUtilizadores;

    @FXML
    private Label labelMensagem;

    /**
     * @param controller controller que trata das regras de gestão de funcionários
     */
    public GestaoFuncionariosViewController(
            GestaoFuncionariosController controller) {

        this.controller = controller;
    }

    /**
     * Inicializa os perfis e a lista de utilizadores.
     */
    @FXML
    private void initialize() {

        campoPerfil.setItems(
                FXCollections.observableArrayList(Perfil.values())
        );

        // Apresenta o nome do perfil em vez do nome técnico do enum.
        campoPerfil.setCellFactory(lista -> new ListCell<Perfil>() {
            @Override
            protected void updateItem(Perfil perfil, boolean vazio) {
                super.updateItem(perfil, vazio);

                if (vazio || perfil == null) {
                    setText(null);
                } else {
                    setText(perfil.getNome());
                }
            }
        });

        campoPerfil.setButtonCell(new ListCell<Perfil>() {
            @Override
            protected void updateItem(Perfil perfil, boolean vazio) {
                super.updateItem(perfil, vazio);

                if (vazio || perfil == null) {
                    setText(null);
                } else {
                    setText(perfil.getNome());
                }
            }
        });

        atualizarLista();
    }

    /**
     * Cria um funcionário quando o gestor carrega no botão.
     */
    @FXML
    private void onCriar() {

        // Os campos são lidos aqui, na thread do JavaFX; só a gravação corre em segundo plano.
        String nome = campoNome.getText();
        String username = campoUsername.getText();
        String password = campoPassword.getText();
        Perfil perfil = campoPerfil.getValue();

        SegundoPlano.gravar(labelMensagem, "Criar funcionário",
                () -> controller.criarFuncionario(nome, username, password, perfil),
                cartao -> {
                    labelMensagem.setText(
                            cartao > 0
                                    ? "Funcionário criado com sucesso. Cartão n.º " + cartao + "."
                                    : "Funcionário criado com sucesso."
                    );

                    limparCampos();
                    atualizarLista();
                },
                erro -> {
                    if (erro instanceof IllegalArgumentException || erro instanceof SecurityException) {
                        labelMensagem.setText(erro.getMessage());
                        return;
                    }

                    labelMensagem.setText(
                            "Não foi possível criar o funcionário: "
                                    + erro.getMessage()
                    );

                    // O funcionário pode ter sido criado e só ter falhado a emissão do cartão.
                    atualizarLista();
                });
    }

    /**
     * Desativa o funcionário selecionado na lista.
     */
    @FXML
    private void onDesativar() {

        FuncionarioComCartao selecionado = listaUtilizadores
                .getSelectionModel()
                .getSelectedItem();

        if (selecionado == null) {
            labelMensagem.setText(
                    "Selecione um utilizador da lista."
            );
            return;
        }

        SegundoPlano.gravar(labelMensagem, "Desativar funcionário",
                () -> {
                    controller.desativarFuncionario(selecionado.getId());
                    return null;
                },
                semResultado -> {
                    labelMensagem.setText(
                            "Utilizador desativado. Já não pode iniciar sessão."
                    );

                    atualizarLista();
                },
                erro -> labelMensagem.setText(
                        erro instanceof IllegalArgumentException || erro instanceof SecurityException
                                ? erro.getMessage()
                                : "Não foi possível desativar o utilizador: " + erro.getMessage()
                ));
            atualizarLista();

        } catch (IllegalArgumentException | SecurityException e) {

            labelMensagem.setText(e.getMessage());

        } catch (RuntimeException e) {

            labelMensagem.setText(
                    "Não foi possível desativar o utilizador: "
                            + e.getMessage()
            );
        }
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

    /**
     * Atualiza a lista de utilizadores.
     */
    private void atualizarLista() {

        List<FuncionarioComCartao> utilizadores;
                this::mostrarUtilizadores,
                erro -> {
            utilizadores = controller.listarFuncionariosComCartao();
                    labelMensagem.setText(
                            "Não foi possível consultar os utilizadores: "
                                    + erro.getMessage()
                    );
                    mostrarUtilizadores(List.of());
                });
    }

    private void mostrarUtilizadores(List<Utilizador> utilizadores) {
        } catch (AcessoDadosException e) {
            labelMensagem.setText(
                    "Não foi possível consultar os utilizadores: "
                            + e.getMessage()
            );
            utilizadores = List.of();
        }

        listaUtilizadores.setItems(
                FXCollections.observableArrayList(utilizadores)
        );

        listaUtilizadores.setCellFactory(lista ->
                new ListCell<FuncionarioComCartao>() {

                    @Override
                    protected void updateItem(
                            FuncionarioComCartao item,
                            boolean vazio) {

                        super.updateItem(item, vazio);

                        if (vazio || item == null) {
                            setText(null);
                        } else {
                            Utilizador utilizador = item.funcionario();

                            String estado = utilizador.isAtivo()
                                    ? "Ativo"
                                    : "Desativado";

                            setText(
                                    utilizador.getId()
                                            + " - "
                                            + utilizador.getNome()
                                            + " | "
                                            + utilizador.getUsername()
                                            + " | "
                                            + utilizador.getPerfil().getNome()
                                            + " | "
                                            + estado
                                            + descreverCartao(item.cartao())
                            );
                        }
                    }
                }
        );
    }

    /**
     * Texto do cartão à frente dos dados do funcionário, como na lista de reservas
     * (ex.: "  |  Cartão 1 (mestre)"); "Sem cartão" se o perfil não tem cartão.
     */
    private static String descreverCartao(CartaoMagnetico cartao) {

        if (cartao == null) {
            return "  |  Sem cartão";
        }

        String texto = "  |  Cartão " + cartao.getNumero();

        if (cartao.isMestre()) {
            texto = texto + " (mestre)";
        }

        if (!cartao.isAtivo()) {
            texto = texto + " (desativado)";
        }

        return texto;
    }

    /**
     * Limpa os campos depois de criar um funcionário.
     */
    private void limparCampos() {

        campoNome.clear();
        campoUsername.clear();
        campoPassword.clear();

        campoPerfil.getSelectionModel().clearSelection();
    }
}