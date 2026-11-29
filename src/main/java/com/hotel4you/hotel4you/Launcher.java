package com.hotel4you.hotel4you;

/**
 * Ponto de entrada do {@code Hotel4You.jar} (jar único gerado com {@code mvn clean package -Pfatjar}).
 * <p>
 * Existe porque uma classe que estende {@code javafx.application.Application} não arranca a
 * partir de um jar fora do module path; esta classe não estende {@code Application} e limita-se
 * a chamar {@link Main#main(String[])}.
 */
public final class Launcher {

    private Launcher() {
    }

    /**
     * Arranca a aplicação.
     *
     * @param args argumentos da linha de comandos
     */
    public static void main(String[] args) {
        Main.main(args);
    }
}
