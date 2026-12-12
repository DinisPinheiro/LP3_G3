package com.hotel4you.hotel4you.Utils;

import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Pasta onde ficam os ficheiros XML e JSON importados. A base de dados guarda só o nome de cada ficheiro.
 */
public class PastaImportacoes {

    private static final int MAX_NOME_FORNECEDOR = 100;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final Path pasta;

    public PastaImportacoes(Path pasta) {
        this.pasta = pasta;
    }

    /**
     * A pasta indicada na variável de ambiente {@code H4Y_IMPORTACOES} (por exemplo, uma pasta partilhada
     * na rede); sem ela, a pasta {@code importacoes} na raiz do projeto.
     */
    public static PastaImportacoes predefinida() {
        String caminho = System.getenv("H4Y_IMPORTACOES");
        if (caminho == null || caminho.isBlank()) {
            caminho = "importacoes";
        }
        return new PastaImportacoes(Path.of(caminho));
    }

    /**
     * Guarda o ficheiro com o nome {@code fornecedor_data_hora.extensão}. Se já existir um com esse nome,
     * acrescenta um número, para nunca apagar um ficheiro anterior.
     *
     * @return o nome com que o ficheiro ficou guardado
     */
    public String guardar(String fornecedor, LocalDateTime quando, FormatoFicheiro formato, byte[] conteudo)
            throws IOException {
        if (conteudo == null || conteudo.length == 0) {
            throw new IllegalArgumentException("O ficheiro está vazio.");
        }
        Files.createDirectories(pasta);
        String base = limpar(fornecedor) + "_" + quando.format(DATA_HORA);
        String nome = base + formato.getExtensao();
        int numero = 2;
        while (true) {
            try {
                Files.write(pasta.resolve(nome), conteudo, StandardOpenOption.CREATE_NEW);
                return nome;
            } catch (FileAlreadyExistsException e) {
                nome = base + "_" + numero + formato.getExtensao();
                numero++;
            }
        }
    }

    public boolean existe(String nome) {
        return Files.isRegularFile(caminho(nome));
    }

    public byte[] ler(String nome) throws IOException {
        return Files.readAllBytes(caminho(nome));
    }

    public void apagar(String nome) throws IOException {
        Files.deleteIfExists(caminho(nome));
    }

    public Path getPasta() {
        return pasta;
    }

    /** Só aceita nomes simples, para nunca ler nem apagar ficheiros fora da pasta. */
    private Path caminho(String nome) {
        if (nome == null || nome.isBlank() || nome.contains("/") || nome.contains("\\")) {
            throw new IllegalArgumentException("Nome de ficheiro inválido: " + nome);
        }
        return pasta.resolve(nome);
    }

    /** Troca por '-' tudo o que não seja letra ou número, porque nem tudo é permitido num nome de ficheiro. */
    private static String limpar(String texto) {
        String limpo = "";
        for (int i = 0; i < texto.length() && i < MAX_NOME_FORNECEDOR; i++) {
            char letra = texto.charAt(i);
            if (Character.isLetterOrDigit(letra)) {
                limpo = limpo + letra;
            } else {
                limpo = limpo + "-";
            }
        }
        return limpo;
    }
}
