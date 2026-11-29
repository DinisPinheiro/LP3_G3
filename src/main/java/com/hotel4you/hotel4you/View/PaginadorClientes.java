package com.hotel4you.hotel4you.View;

import com.hotel4you.hotel4you.Controller.GestaoClientesController;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Pagina;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;

import javafx.util.Duration;

import java.util.function.Consumer;

/**
 * Liga uma lista de clientes aos botões "Anterior" e "Seguinte" e ao texto "Página x de y", pedindo ao
 * {@link GestaoClientesController} só uma página de cada vez (S4-07). É usado nos ecrãs de clientes e de
 * reservas para a lista aparecer depressa mesmo com muitos clientes registados.
 * Não tem regras de negócio: só mostra a página que o controller devolve.
 * <p>
 * S7-05: a consulta corre em segundo plano, para a lista não bloquear o ecrã numa rede lenta. Ao escrever
 * na pesquisa, espera {@value #ESPERA_PESQUISA_MS} ms depois da última tecla antes de consultar, em vez de
 * ir à base de dados a cada letra. Se chegar a resposta de uma pesquisa antiga, é ignorada.
 */
final class PaginadorClientes {

    private final GestaoClientesController controller;
    private final ListView<Cliente> lista;
    private final Button botaoAnterior;
    private final Label etiquetaPagina;
    private final Button botaoSeguinte;
    private final int porPagina;
    private final Consumer<String> aoFalhar;

    /** Tempo de espera depois da última tecla antes de pesquisar. */
    static final int ESPERA_PESQUISA_MS = 300;

    private final PauseTransition esperaPesquisa = new PauseTransition(Duration.millis(ESPERA_PESQUISA_MS));

    private String pesquisa = "";
    private int paginaAtual = 0;
    /** Número do último pedido feito; as respostas de pedidos mais antigos são ignoradas. */
    private int ultimoPedido = 0;

    /**
     * @param controller     controller que devolve as páginas de clientes
     * @param lista          lista onde a página é mostrada
     * @param botaoAnterior  botão da página anterior
     * @param etiquetaPagina texto "Página x de y"
     * @param botaoSeguinte  botão da página seguinte
     * @param porPagina      clientes por página
     * @param aoFalhar       recebe a mensagem de erro se não for possível consultar os clientes
     */
    PaginadorClientes(GestaoClientesController controller, ListView<Cliente> lista, Button botaoAnterior,
                      Label etiquetaPagina, Button botaoSeguinte, int porPagina, Consumer<String> aoFalhar) {
        this.controller = controller;
        this.lista = lista;
        this.botaoAnterior = botaoAnterior;
        this.etiquetaPagina = etiquetaPagina;
        this.botaoSeguinte = botaoSeguinte;
        this.porPagina = porPagina;
        this.aoFalhar = aoFalhar;
        esperaPesquisa.setOnFinished(evento -> mostrar());
    }

    /**
     * Mostra a primeira página dos clientes que correspondem à pesquisa.
     *
     * @param texto parte do nome ou do NIF/documento; vazio mostra todos
     */
    void pesquisar(String texto) {
        pesquisa = texto == null ? "" : texto;
        paginaAtual = 0;
        // Recomeça a contagem a cada tecla: só pesquisa quando o utilizador parar de escrever.
        esperaPesquisa.playFromStart();
    }

    /** Volta a ler a página atual (por exemplo, depois de registar um cliente). */
    void recarregar() {
        mostrar();
    }

    /** Vai para a página anterior, se existir. */
    void anterior() {
        paginaAtual = Math.max(0, paginaAtual - 1);
        mostrar();
    }

    /** Vai para a página seguinte, se existir. */
    void seguinte() {
        paginaAtual++;
        mostrar();
    }

    private void mostrar() {
        esperaPesquisa.stop();
        int pedido = ++ultimoPedido;
        String texto = pesquisa;
        int numero = paginaAtual;
        etiquetaPagina.setText("A carregar...");
        SegundoPlano.executar("Página de clientes", () -> controller.consultarPagina(texto, numero, porPagina),
                pagina -> {
                    if (pedido == ultimoPedido) {
                        mostrarPagina(pagina);
                    }
                },
                erro -> {
                    if (pedido == ultimoPedido) {
                        lista.setItems(FXCollections.observableArrayList());
                        etiquetaPagina.setText("");
                        botaoAnterior.setDisable(true);
                        botaoSeguinte.setDisable(true);
                        aoFalhar.accept(erro.getMessage());
                    }
                });
    }

    private void mostrarPagina(Pagina<Cliente> pagina) {
        paginaAtual = pagina.numero();
        lista.setItems(FXCollections.observableArrayList(pagina.itens()));
        etiquetaPagina.setText("Página " + (pagina.numero() + 1) + " de " + pagina.totalPaginas()
                + "  (" + pagina.total() + " cliente(s))");
        botaoAnterior.setDisable(!pagina.temAnterior());
        botaoSeguinte.setDisable(!pagina.temSeguinte());
    }
}
