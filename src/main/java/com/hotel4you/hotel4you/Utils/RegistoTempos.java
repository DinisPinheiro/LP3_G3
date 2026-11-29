package com.hotel4you.hotel4you.Utils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Guarda os tempos de resposta das operações num ficheiro CSV (S7-05), para se poderem comparar redes
 * diferentes (casa, ISEP, dados móveis). Cada operação feita em segundo plano acrescenta uma linha.
 * <p>
 * O ficheiro fica em {@code logs/tempos-resposta.csv}, na pasta onde a aplicação corre (no IntelliJ, a
 * raiz do projeto). Usa ";" para abrir bem no Excel em português. Se não for possível escrever, a
 * aplicação continua normalmente.
 */
public final class RegistoTempos {

    /** Ficheiro onde ficam os tempos (pode ser mudado com -Dhotel4you.tempos=caminho). */
    public static final Path FICHEIRO = Path.of(System.getProperty("hotel4you.tempos",
            "logs/tempos-resposta.csv"));

    static final String CABECALHO = "data_hora;rede;operacao;resultado;total_ms;ligacao_ms;consulta_ms;"
            + "ligacoes_novas;ligacoes_reutilizadas";

    private static final Logger LOG = Logger.getLogger(RegistoTempos.class.getName());
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private RegistoTempos() {
    }

    /**
     * Acrescenta uma linha ao ficheiro de tempos.
     *
     * @param rede        rede usada (ex.: "dados móveis")
     * @param operacao    nome da operação (ex.: "Reservas ativas")
     * @param resultado   "ok" ou o tipo de erro
     * @param totalMs     tempo total da operação
     * @param ligacaoMs   parte do tempo gasta a obter ligações
     * @param novas       ligações abertas ao servidor
     * @param reutilizadas ligações que vieram do pool
     */
    public static void registar(String rede, String operacao, String resultado, long totalMs, long ligacaoMs,
                                int novas, int reutilizadas) {
        registar(FICHEIRO, linha(LocalDateTime.now(), rede, operacao, resultado, totalMs, ligacaoMs, novas,
                reutilizadas));
    }

    static String linha(LocalDateTime quando, String rede, String operacao, String resultado, long totalMs,
                        long ligacaoMs, int novas, int reutilizadas) {
        return String.join(";", FORMATO.format(quando), limpar(rede), limpar(operacao), limpar(resultado),
                String.valueOf(totalMs), String.valueOf(ligacaoMs), String.valueOf(Math.max(0, totalMs - ligacaoMs)),
                String.valueOf(novas), String.valueOf(reutilizadas));
    }

    static synchronized void registar(Path ficheiro, String linha) {
        try {
            Path pasta = ficheiro.toAbsolutePath().getParent();
            if (pasta != null) {
                Files.createDirectories(pasta);
            }
            if (!Files.exists(ficheiro)) {
                Files.writeString(ficheiro, CABECALHO + System.lineSeparator(), StandardCharsets.UTF_8);
            }
            Files.writeString(ficheiro, linha + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOG.log(Level.FINE, "Não foi possível escrever no registo de tempos", e);
        }
    }

    /** Tira os ";" e as mudanças de linha, para não estragar as colunas. */
    private static String limpar(String texto) {
        return texto == null ? "" : texto.replace(';', ',').replace('\n', ' ').replace('\r', ' ');
    }
}
