package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.LoginController;
import com.hotel4you.hotel4you.Controller.AcessoDadosException;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

/**
 * ViewController do ecrã de login ({@code LoginView.fxml}). Só trata de ler os campos e mostrar mensagens;
 * a validação das credenciais é feita pelo {@link LoginController}.
 */
public class LoginViewController {

    private final LoginController loginController;

    @FXML
    private TextField campoUsername;
    @FXML
    private PasswordField campoPassword;
    @FXML
    private Label labelErro;

    /**
     * @param loginController controller que autentica os utilizadores
     */
    public LoginViewController(LoginController loginController) {
        this.loginController = loginController;
    }

    /**
     * Chamado pelo botão "Entrar" (ou Enter na palavra-chave). A consulta corre em segundo plano (S7-05),
     * com o ecrã desativado até haver resposta, para a janela não bloquear numa rede lenta.
     */
    @FXML
    private void onEntrar() {
        String username = campoUsername.getText();
        String password = campoPassword.getText();
        labelErro.setText("A entrar...");
        SegundoPlano.executar(labelErro, "Login", () -> loginController.autenticar(username, password),
                entrou -> {
                    if (entrou) {
                        Navegador.mudarPara("MenuPrincipalView.fxml", "Hotel4You");
                    } else {
                        labelErro.setText("Utilizador ou palavra-chave inválidos. Tente novamente.");
                        campoPassword.clear();
                        campoPassword.requestFocus();
                    }
                },
                erro -> labelErro.setText(erro instanceof AcessoDadosException
                        ? "Não foi possível aceder aos dados: " + erro.getMessage()
                        : erro.getMessage()));
    }

    /** Chamado pelo botão "Picar cartão": abre a janela de picagem, que não precisa de login (S6-06). */
    @FXML
    private void onPicarCartao() {
        Navegador.mudarPara("PicagemCartaoView.fxml", "Hotel4You - Picagem de cartão");
    }

    /** Chamado pelo botão "Sair". */
    @FXML
    private void onSair() {
        Platform.exit();
    }
}