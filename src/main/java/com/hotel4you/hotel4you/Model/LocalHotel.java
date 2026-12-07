package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Utils.Constantes;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

/**
 * Local do hotel onde um cartão pode ser picado (tabela {@code dbo.LocalHotel}).
 * <p>
 * Cada local tem um código estável (ex.: {@code RESTAURANTE}) e fica num piso do hotel
 * ({@link Constantes}). O local {@link #QUARTO} é especial: representa qualquer quarto, por isso não
 * tem piso próprio; o piso é o do quarto escolhido na picagem.
 * <p>
 * Um local pode <b>exigir um serviço</b> ({@link #isExigeServico()}): um cartão de cliente só o abre se a
 * reserva tiver um serviço ligado a esse local ({@link Servico#getLocal()}), por exemplo o campo de padel.
 * O gestor cria e configura os locais na janela de locais ({@code GestaoLocaisView.fxml}).
 */
public class LocalHotel {

    /** Qualquer quarto de dormidas (pisos 2 e 3); exige o número do quarto na picagem. */
    public static final String QUARTO = "QUARTO";
    public static final String RESTAURANTE = "RESTAURANTE";
    public static final String PISCINA = "PISCINA";
    public static final String COZINHA = "COZINHA";
    public static final String RECECAO = "RECECAO";
    public static final String BAR = "BAR";
    public static final String CONFERENCIAS = "CONFERENCIAS";
    public static final String ARMAZEM = "ARMAZEM";

    private final int id;
    private final String codigo;
    private final String nome;
    private final Integer piso;
    private final boolean exigeServico;

    /** Tamanho máximo do código (coluna {@code Codigo} de {@code dbo.LocalHotel}). */
    public static final int MAX_CODIGO = 30;

    /**
     * Cria um local. O restaurante e a piscina exigem serviço (como sempre); os restantes não.
     *
     * @param id     identificador (0 se ainda não foi guardado)
     * @param codigo código do local, em maiúsculas (ex.: {@code PISCINA})
     * @param nome   nome para mostrar ao utilizador (ex.: "Piscina")
     * @param piso   piso do local; tem de ser {@code null} no {@link #QUARTO} e um piso válido nos outros
     * @throws IllegalArgumentException se faltar o código ou o nome, ou se o piso não for coerente com o local
     */
    public LocalHotel(int id, String codigo, String nome, Integer piso) {
        this(id, codigo, nome, piso, exigeServicoPorOmissao(codigo));
    }

    /**
     * @param id           identificador (0 se ainda não foi guardado)
     * @param codigo       código do local, em maiúsculas (ex.: {@code CAMPO_DE_PADEL})
     * @param nome         nome para mostrar ao utilizador (ex.: "Campo de padel")
     * @param piso         piso do local; tem de ser {@code null} no {@link #QUARTO} e um piso válido nos outros
     * @param exigeServico {@code true} se um cartão de cliente só abre o local com um serviço ligado a ele na
     *                     reserva (sempre {@code false} no quarto)
     * @throws IllegalArgumentException se faltar o código ou o nome, ou se o piso não for coerente com o local
     */
    public LocalHotel(int id, String codigo, String nome, Integer piso, boolean exigeServico) {
        this.id = id;
        this.codigo = exigirTexto(codigo, "código").toUpperCase(Locale.ROOT);
        this.nome = exigirTexto(nome, "nome");
        if (this.codigo.length() > MAX_CODIGO) {
            throw new IllegalArgumentException("O código do local não pode ter mais de " + MAX_CODIGO + " caracteres.");
        }
        if (QUARTO.equals(this.codigo)) {
            this.piso = null;
        } else {
            if (piso == null || !Constantes.pisoValido(piso)) {
                throw new IllegalArgumentException("O local '" + this.codigo + "' precisa de um piso válido.");
            }
            this.piso = piso;
        }
        this.exigeServico = !QUARTO.equals(this.codigo) && exigeServico;
    }

    /**
     * Gera o código de um local novo a partir do nome: maiúsculas, sem acentos e com {@code _} no lugar dos
     * espaços e símbolos (ex.: "Campo de padel" dá {@code CAMPO_DE_PADEL}).
     *
     * @param nome nome do local
     * @return o código, com no máximo {@link #MAX_CODIGO} caracteres; vazio se o nome não tiver letras nem números
     */
    public static String gerarCodigo(String nome) {
        if (nome == null) {
            return "";
        }
        String semAcentos = Normalizer.normalize(nome.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String codigo = semAcentos.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        return codigo.length() > MAX_CODIGO ? codigo.substring(0, MAX_CODIGO).replaceAll("_+$", "") : codigo;
    }

    private static boolean exigeServicoPorOmissao(String codigo) {
        String maiusculas = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        return RESTAURANTE.equals(maiusculas) || PISCINA.equals(maiusculas);
    }

    /** @return {@code true} se o local é um quarto (o piso depende do quarto escolhido) */
    public boolean isQuarto() {
        return QUARTO.equals(codigo);
    }

    public int getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    /** @return o piso do local, ou {@code null} se for o {@link #QUARTO} */
    public Integer getPiso() {
        return piso;
    }

    /**
     * @return {@code true} se um cartão de cliente só abre este local quando a reserva tem um serviço ligado
     *         a ele (o restaurante, a piscina e os locais criados pelo gestor para um serviço)
     */
    public boolean isExigeServico() {
        return exigeServico;
    }

    @Override
    public boolean equals(Object outro) {
        return outro instanceof LocalHotel local && codigo.equals(local.codigo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(codigo);
    }

    /** Mostra o nome, que é o que aparece nas listas de escolha. */
    @Override
    public String toString() {
        return nome;
    }

    private static String exigirTexto(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("O campo '" + campo + "' é obrigatório.");
        }
        return valor.trim();
    }
}
