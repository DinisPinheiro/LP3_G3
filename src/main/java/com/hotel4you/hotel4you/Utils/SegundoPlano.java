package com.hotel4you.hotel4you.Utils;

import com.hotel4you.hotel4you.DAO.LigacaoIndisponivelException;
import com.hotel4you.hotel4you.DAO.db.DBConnection;
import javafx.concurrent.Task;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Corre operações demoradas (acessos à base de dados) fora da thread da interface JavaFX (S6-01),
 * para que os ecrãs não bloqueiem enquanto se espera pelo servidor.
 * <p>
 * O trabalho corre numa thread própria. O resultado (ou o erro) volta depois à thread do JavaFX,
 * que é a única onde se pode mexer no ecrã. As operações correm uma de cada vez, pela ordem em que
 * foram pedidas, para que uma consulta antiga nunca apareça por cima de uma mais recente.
 * <p>
 * S7-05:
 * <ul>
 *     <li>O tempo de cada operação fica na consola e no ficheiro {@link RegistoTempos#FICHEIRO}, separado
 *     em "obter ligação" e "consulta".</li>
 *     <li>Se a operação falhar por causa da rede (sem ligação ou tempo esgotado), aparece uma janela com
 *     o botão "Tentar novamente". Nas consultas pode-se repetir sempre. Nas gravações ({@link #gravar})
 *     só se oferece a repetição quando a ligação nem chegou a abrir, porque aí de certeza que nada foi
 *     gravado; se a rede falhou a meio, pede-se ao utilizador que confirme antes de repetir.</li>
 *     <li>Enquanto uma gravação corre, o ecrã fica desativado, para não se gravar duas vezes.</li>
 * </ul>
 */
public final class SegundoPlano {

    /** Mensagem mostrada quando a rede falha numa consulta. */
    public static final String MENSAGEM_FALHA_LIGACAO = "A base de dados não respondeu (rede lenta ou sem ligação). "
            + "Verifique a rede e tente novamente.";

    /** Mensagem mostrada quando a rede falha a meio de uma gravação. */
    public static final String MENSAGEM_FALHA_GRAVACAO = "A ligação à base de dados falhou durante a gravação. "
            + "Confirme na lista se a operação ficou feita antes de a repetir.";

    private static final Logger LOG = Logger.getLogger(SegundoPlano.class.getName());

    /** Uma só thread "de fundo"; é daemon para não impedir a aplicação de fechar. */
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(trabalho -> {
        Thread thread = new Thread(trabalho, "hotel4you-base-de-dados");
        thread.setDaemon(true);
        return thread;
    });

    /** Operações que falharam por causa da rede e esperam pela resposta na janela "Tentar novamente". */
    private static final List<Repeticao> A_REPETIR = new ArrayList<>();
    private static boolean janelaAberta;

    private record Repeticao(Runnable repetir, Runnable desistir) {
    }

    private SegundoPlano() {
    }

    /**
     * Corre uma consulta em segundo plano e entrega o resultado na thread do JavaFX. Se a rede falhar,
     * o utilizador pode tentar novamente.
     *
     * @param descricao  nome da operação, usado no registo do tempo (ex.: "Reservas ativas")
     * @param trabalho   operação demorada; não pode mexer no ecrã
     * @param aoTerminar recebe o resultado, já na thread do JavaFX
     * @param aoFalhar   recebe o erro, já na thread do JavaFX (por exemplo, dados inválidos ou sem rede)
     * @param <T>        tipo do resultado
     */
    public static <T> void executar(String descricao, Supplier<T> trabalho,
                                    Consumer<T> aoTerminar, Consumer<RuntimeException> aoFalhar) {
        correr(descricao, trabalho, aoTerminar, aoFalhar, null, false);
    }

    /**
     * Igual a {@link #executar(String, Supplier, Consumer, Consumer)}, mas desativa o ecrã de {@code ecra}
     * enquanto a consulta corre (por exemplo, no login, para não se carregar duas vezes em "Entrar").
     *
     * @param ecra       qualquer elemento do ecrã a desativar; pode ser null
     * @param descricao  nome da operação, usado no registo do tempo
     * @param trabalho   operação demorada; não pode mexer no ecrã
     * @param aoTerminar recebe o resultado, já na thread do JavaFX
     * @param aoFalhar   recebe o erro, já na thread do JavaFX
     * @param <T>        tipo do resultado
     */
    public static <T> void executar(Node ecra, String descricao, Supplier<T> trabalho,
                                    Consumer<T> aoTerminar, Consumer<RuntimeException> aoFalhar) {
        correr(descricao, trabalho, aoTerminar, aoFalhar, ecra, false);
    }

    /**
     * Corre uma gravação em segundo plano. Enquanto corre, o ecrã de {@code ecra} fica desativado (para
     * não se carregar duas vezes no botão). Se a rede falhar antes de a ligação abrir, o utilizador pode
     * tentar novamente; se falhar a meio, é avisado para confirmar se ficou gravado.
     *
     * @param ecra       qualquer elemento do ecrã (usado para encontrar a janela a desativar); pode ser null
     * @param descricao  nome da operação, usado no registo do tempo (ex.: "Criar reserva")
     * @param trabalho   operação demorada; não pode mexer no ecrã
     * @param aoTerminar recebe o resultado, já na thread do JavaFX
     * @param aoFalhar   recebe o erro, já na thread do JavaFX
     * @param <T>        tipo do resultado (use {@code Void} e devolva {@code null} se não houver)
     */
    public static <T> void gravar(Node ecra, String descricao, Supplier<T> trabalho,
                                  Consumer<T> aoTerminar, Consumer<RuntimeException> aoFalhar) {
        correr(descricao, trabalho, aoTerminar, aoFalhar, ecra, true);
    }

    private static <T> void correr(String descricao, Supplier<T> trabalho, Consumer<T> aoTerminar,
                                   Consumer<RuntimeException> aoFalhar, Node ecra, boolean gravacao) {
        Parent raiz = ecra == null || ecra.getScene() == null ? null : ecra.getScene().getRoot();
        ocupar(raiz, true);

        Task<T> tarefa = new Task<>() {
            @Override
            protected T call() {
                long inicio = System.nanoTime();
                DBConnection.iniciarMedicao();
                String resultado = "ok";
                try {
                    return trabalho.get();
                } catch (RuntimeException e) {
                    resultado = DBConnection.eFalhaDeLigacao(e) ? "falha de rede" : "erro";
                    throw e;
                } finally {
                    long ms = (System.nanoTime() - inicio) / 1_000_000;
                    DBConnection.Medicao medicao = DBConnection.terminarMedicao();
                    String linha = "Tempo de resposta - " + descricao + ": " + ms + " ms (obter ligação: "
                            + medicao.msLigacao() + " ms, " + medicao.novas() + " nova(s), "
                            + medicao.reutilizadas() + " reutilizada(s); consulta: "
                            + Math.max(0, ms - medicao.msLigacao()) + " ms, " + medicao.consultas()
                            + " consulta(s) à base de dados) [" + resultado + "]";
                    LOG.info(linha);
                    RegistoTempos.registar(DBConnection.rede(), descricao, resultado, ms, medicao.msLigacao(),
                            medicao.novas(), medicao.reutilizadas());
                }
            }
        };
        tarefa.setOnSucceeded(evento -> {
            ocupar(raiz, false);
            aoTerminar.accept(tarefa.getValue());
        });
        tarefa.setOnFailed(evento -> {
            ocupar(raiz, false);
            Throwable erro = tarefa.getException();
            // O ecrã só mostra uma mensagem curta; o erro completo (com a causa) fica na consola.
            LOG.log(Level.WARNING, "Falhou - " + descricao, erro);
            tratarFalha(erro, gravacao,
                    () -> correr(descricao, trabalho, aoTerminar, aoFalhar, ecra, gravacao),
                    aoFalhar);
        });
        EXECUTOR.execute(tarefa);
    }

    private static void tratarFalha(Throwable erro, boolean gravacao, Runnable repetir,
                                    Consumer<RuntimeException> aoFalhar) {
        if (!DBConnection.eFalhaDeLigacao(erro)) {
            aoFalhar.accept(comoRuntime(erro));
            return;
        }
        boolean nadaFoiGravado = temCausa(erro, LigacaoIndisponivelException.class);
        if (gravacao && !nadaFoiGravado) {
            // A rede falhou a meio de uma gravação: pode ter ficado gravada. Não se repete sozinha.
            aoFalhar.accept(new IllegalStateException(MENSAGEM_FALHA_GRAVACAO, erro));
            return;
        }
        pedirParaRepetir(new Repeticao(repetir,
                () -> aoFalhar.accept(new IllegalStateException(MENSAGEM_FALHA_LIGACAO, erro))));
    }

    /**
     * Junta numa só janela todas as operações que falharam por causa da rede (por exemplo, um ecrã que
     * carrega três listas). "Tentar novamente" repete todas; "Cancelar" mostra o erro em cada ecrã.
     */
    private static void pedirParaRepetir(Repeticao repeticao) {
        A_REPETIR.add(repeticao);
        if (janelaAberta) {
            return;
        }
        janelaAberta = true;

        ButtonType tentar = new ButtonType("Tentar novamente", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alerta = new Alert(Alert.AlertType.WARNING, MENSAGEM_FALHA_LIGACAO, tentar, cancelar);
        alerta.setTitle("Hotel4You");
        alerta.setHeaderText("Sem resposta da base de dados");
        alerta.setOnHidden(evento -> {
            boolean repetir = alerta.getResult() == tentar;
            List<Repeticao> pendentes = new ArrayList<>(A_REPETIR);
            A_REPETIR.clear();
            janelaAberta = false;
            for (Repeticao pendente : pendentes) {
                (repetir ? pendente.repetir() : pendente.desistir()).run();
            }
        });
        alerta.show();
    }

    /** Desativa (ou volta a ativar) o ecrã durante uma gravação e mostra o cursor de espera. */
    private static void ocupar(Parent raiz, boolean ocupado) {
        if (raiz == null) {
            return;
        }
        Object guardado = raiz.getProperties().getOrDefault("hotel4you.gravacoes", 0);
        int emCurso = Math.max(0, (guardado instanceof Integer n ? n : 0) + (ocupado ? 1 : -1));
        raiz.getProperties().put("hotel4you.gravacoes", emCurso);
        raiz.setDisable(emCurso > 0);
        raiz.setCursor(emCurso > 0 ? Cursor.WAIT : Cursor.DEFAULT);
    }

    private static boolean temCausa(Throwable erro, Class<? extends Throwable> tipo) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (tipo.isInstance(causa)) {
                return true;
            }
            if (causa.getCause() == causa) {
                break;
            }
        }
        return false;
    }

    /** Os erros chegam como {@link Throwable}; os ecrãs só tratam {@link RuntimeException}. */
    private static RuntimeException comoRuntime(Throwable erro) {
        if (erro instanceof RuntimeException e) {
            return e;
        }
        return new IllegalStateException("Ocorreu um erro inesperado. Tente novamente.", erro);
    }
}
