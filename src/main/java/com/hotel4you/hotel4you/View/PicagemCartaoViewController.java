package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.PassagemController;
import com.hotel4you.hotel4you.Controller.PassagemController.InfoCartao;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.SegundoPlano;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * ViewController da janela de picagem ({@code PicagemCartaoView.fxml}), aberta a partir do login
 * (S6-06). Só lê os campos e mostra mensagens; as regras de acesso estão no {@link PassagemController}.
 * <p>
 * Qualquer pessoa pode picar sem ter feito login. Quando se indica o número do cartão (Enter ou ao
 * sair do campo), a janela pergunta ao controller de que tipo é o cartão e <b>atualiza-se</b>: só oferece
 * os locais que o perfil do dono pode picar (tabela de acessos por perfil) e só pede o NIF aos clientes.
 * Os funcionários e os gestores indicam só o cartão e o local. Os locais são lidos outra vez a cada
 * verificação, para aparecerem os que o gestor criou depois de a janela abrir (ex.: o local de um serviço).
 */
public class PicagemCartaoViewController {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final String ESTILO_ERRO = "-fx-text-fill: #c0392b;";
    private static final String ESTILO_SUCESSO = "-fx-text-fill: #1e8449;";

    private final PassagemController controller;

    /** Todos os locais do hotel, para repor a lista quando o cartão muda. */
    private final List<LocalHotel> todosOsLocais = new ArrayList<>();

    @FXML
    private TextField campoCartao;

    @FXML
    private TextField campoNif;

    @FXML
    private ComboBox<LocalHotel> campoLocal;

    @FXML
    private TextField campoQuarto;

    @FXML
    private Button botaoPicar;

    @FXML
    private Label labelMensagem;

    /**
     * @param controller controller que aplica as regras de acesso e regista as passagens
     */
    public PicagemCartaoViewController(PassagemController controller) {
        this.controller = controller;
    }

    @FXML
    private void initialize() {
        // O número do quarto só faz sentido quando o local escolhido é o quarto.
        campoLocal.valueProperty().addListener((observavel, anterior, escolhido) -> {
            boolean quarto = escolhido != null && escolhido.isQuarto();
            campoQuarto.setDisable(!quarto);
            if (!quarto) {
                campoQuarto.clear();
            }
        });

        // Se o número do cartão mudar, o que a janela sabia do cartão anterior deixa de valer.
        campoCartao.textProperty().addListener((observavel, anterior, novo) -> reporLocais());

        // Ao sair do campo do cartão, a janela verifica o cartão (o Enter faz o mesmo).
        campoCartao.focusedProperty().addListener((observavel, tinha, tem) -> {
            if (!tem) {
                verificarCartao();
            }
        });

        SegundoPlano.executar(
                "Locais do hotel",
                controller::listarLocais,
                locais -> {
                    todosOsLocais.clear();
                    todosOsLocais.addAll(locais);
                    reporLocais();
                },
                erro -> mostrarErro(erro.getMessage())
        );
    }

    /**
     * Pergunta ao controller de que tipo é o cartão e atualiza a janela: locais permitidos e campo do
     * NIF. Chamado ao carregar Enter no número do cartão ou ao sair do campo.
     */
    @FXML
    private void verificarCartao() {
        String texto = campoCartao.getText() == null ? "" : campoCartao.getText().trim();
        if (texto.isEmpty()) {
            return;
        }

        int numero;
        try {
            numero = Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            mostrarErro("O número do cartão tem de ser um número.");
            return;
        }

        SegundoPlano.executar(
                "Verificar cartão",
                // Os locais voltam a ser lidos: o gestor pode ter criado locais depois de esta janela abrir.
                () -> new CartaoELocais(controller.informacaoDoCartao(numero), controller.listarLocais()),
                resposta -> {
                    // Se o utilizador já escreveu outro número entretanto, esta resposta já não vale.
                    if (texto.equals(campoCartao.getText().trim())) {
                        todosOsLocais.clear();
                        todosOsLocais.addAll(resposta.locais());
                        aplicarInformacao(resposta.info());
                    }
                },
                erro -> mostrarErro(erro.getMessage())
        );
    }

    /** O que se sabe do cartão e a lista de locais atual. */
    private record CartaoELocais(InfoCartao info, List<LocalHotel> locais) {
    }

    /** Chamado pelo botão "Picar cartão" (ou Enter). */
    @FXML
    private void picar() {
        int cartao;
        Integer quarto = null;
        try {
            cartao = Integer.parseInt(campoCartao.getText().trim());
            if (!campoQuarto.getText().isBlank()) {
                quarto = Integer.parseInt(campoQuarto.getText().trim());
            }
        } catch (NumberFormatException e) {
            mostrarErro("Introduza números válidos para o cartão e o quarto.");
            return;
        }

        LocalHotel local = campoLocal.getValue();
        if (local == null) {
            mostrarErro("Escolha um local.");
            return;
        }

        String nif = campoNif.getText();
        String codigoLocal = local.getCodigo();
        Integer numeroQuarto = quarto;

        botaoPicar.setDisable(true);
        SegundoPlano.gravar(
                botaoPicar,
                "Picagem de cartão",
                () -> controller.picar(cartao, nif, codigoLocal, numeroQuarto),
                passagem -> {
                    botaoPicar.setDisable(false);
                    mostrarSucesso(passagem, local);
                    // Limpa os dados do cartão para a pessoa seguinte.
                    campoCartao.clear();
                    campoNif.clear();
                    campoQuarto.clear();
                },
                erro -> {
                    botaoPicar.setDisable(false);
                    mostrarErro(erro.getMessage());
                }
        );
    }

    /** Chamado pelo botão "Voltar ao login". */
    @FXML
    private void voltar() {
        Navegador.mudarPara("LoginView.fxml", "Hotel4You - Login");
    }

    /** Filtra os locais pelo perfil do cartão e liga ou desliga o campo do NIF. */
    private void aplicarInformacao(InfoCartao info) {
        List<LocalHotel> permitidos = new ArrayList<>();
        for (LocalHotel local : todosOsLocais) {
            if (info.codigosLocais().contains(local.getCodigo())) {
                permitidos.add(local);
            }
        }

        campoLocal.getItems().setAll(permitidos);
        campoLocal.getSelectionModel().selectFirst();

        campoNif.setDisable(!info.exigeNif());
        if (!info.exigeNif()) {
            campoNif.clear();
        }

        if (!info.ativo()) {
            mostrarErro("O cartão está desativado.");
        } else {
            labelMensagem.setText("");
        }
    }

    /** Volta a mostrar todos os locais e o campo do NIF, como antes de se conhecer o cartão. */
    private void reporLocais() {
        campoNif.setDisable(false);
        if (!todosOsLocais.isEmpty()) {
            campoLocal.getItems().setAll(todosOsLocais);
            campoLocal.getSelectionModel().selectFirst();
        }
    }

    private void mostrarSucesso(Passagem passagem, LocalHotel local) {
        String onde = local.isQuarto() && passagem.getNumeroQuarto() != null
                ? "quarto " + passagem.getNumeroQuarto()
                : local.getNome();
        labelMensagem.setStyle(ESTILO_SUCESSO);
        labelMensagem.setText("Acesso permitido: " + onde + ", às " + passagem.getDataHora().format(HORA) + ".");
    }

    private void mostrarErro(String mensagem) {
        labelMensagem.setStyle(ESTILO_ERRO);
        labelMensagem.setText(mensagem);
    }
}