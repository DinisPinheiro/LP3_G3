package com.hotel4you.hotel4you;

import com.hotel4you.hotel4you.Controller.AcessoDadosException;
import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        // Qualquer erro que nenhum ecrã tratou aparece numa janela, em vez de a aplicação parecer parada (S6-01).
        Thread.setDefaultUncaughtExceptionHandler((thread, erro) -> mostrarErroNaoTratado(erro));

        // Os ecrãs são criados quando se abrem, com os controllers de que precisam (ver Dependencias).
        Navegador.iniciar(stage, new Dependencias()::criarEcra);

        Navegador.mudarPara(
                "LoginView.fxml",
                "Hotel4You - Login"
        );

        stage.show();

        avisarSeNaoHouverLigacao();
    }


    // Verifica a ligação à base de dados em segundo plano, para a janela de login abrir logo (S6-01).
    // A ligação aberta fica no pool, por isso o primeiro ecrã já não espera por ela (S7-05).
    // Se for a rede, o SegundoPlano já mostrou "Tentar novamente"; os outros erros (ex.: falta o
    // db.properties) aparecem aqui. A aplicação continua aberta.
    private void avisarSeNaoHouverLigacao() {

        SegundoPlano.executar(
                "Verificar ligação à base de dados",
                () -> {
                    DBConnection.verificarLigacao();
                    return null;
                },
                semErro -> { },
                erro -> {
                    if (!DBConnection.eFalhaDeLigacao(erro)) {
                        mostrarAlerta("Sem ligação à base de dados", erro.getMessage());
                    }
                }
        );
    }


    // Ao fechar a aplicação, fecha as ligações guardadas no pool (S7-05).
    @Override
    public void stop() {

        DBConnection.fecharTodas();
    }


    // Mostra numa janela um erro que nenhum ecrã tratou. Se a causa for a base de dados,
    // mostra a mensagem do DAO (ex.: "Não foi possível ligar à base de dados...").
    private static void mostrarErroNaoTratado(Throwable erro) {

        erro.printStackTrace();

        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {

            if (causa instanceof DAOException || causa instanceof AcessoDadosException) {

                mostrarAlerta("Erro no acesso à base de dados", causa.getMessage());
                return;
            }
        }

        mostrarAlerta("Ocorreu um erro inesperado", "Tente novamente. Detalhe: " + erro);
    }


    // Mostra uma janela de erro (sempre na thread do JavaFX).
    private static void mostrarAlerta(String cabecalho, String mensagem) {

        Platform.runLater(() -> {

            Alert alerta = new Alert(
                    Alert.AlertType.ERROR,
                    mensagem
            );

            alerta.setTitle("Hotel4You");

            alerta.setHeaderText(cabecalho);

            alerta.show();
        });
    }


    public static void main(String[] args) {

        launch(args);
    }
}
