package com.hotel4you.hotel4you.API;

import com.hotel4you.hotel4you.API.ParkingApiException.Motivo;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

/**
 * Endereço e credenciais da API, lidos de {@code parking.properties} (fora do git) ou das variáveis de
 * ambiente {@code HOTEL4YOU_PARKING_URL}, {@code _USER} e {@code _PASSWORD}, que têm prioridade.
 *
 * @param url        endereço base, terminado em {@code /api/}
 * @param utilizador utilizador do BasicAuth
 * @param password   palavra-passe do BasicAuth
 * @param limite     tempo máximo de cada pedido
 */
public record ConfiguracaoParking(String url, String utilizador, String password, Duration limite) {

    private static final Path FICHEIRO = Path.of("parking.properties");

    /**
     * @return a configuração
     * @throws ParkingApiException se faltar algum valor ou o ficheiro não puder ser lido
     */
    public static ConfiguracaoParking carregar() {
        Properties p = new Properties();
        if (Files.exists(FICHEIRO)) {
            try (Reader leitor = Files.newBufferedReader(FICHEIRO, StandardCharsets.UTF_8)) {
                p.load(leitor);
            } catch (IOException e) {
                throw new ParkingApiException(Motivo.CONFIGURACAO, "Não foi possível ler " + FICHEIRO + ".", e);
            }
        }
        return new ConfiguracaoParking(valor(p, "url"), valor(p, "user"), valor(p, "password"),
                Duration.ofSeconds(10));
    }

    private static String valor(Properties p, String nome) {
        String ambiente = System.getenv("HOTEL4YOU_PARKING_" + nome.toUpperCase(java.util.Locale.ROOT));
        String valor = ambiente != null ? ambiente : p.getProperty("parking." + nome);
        if (valor == null || valor.isBlank()) {
            throw new ParkingApiException(Motivo.CONFIGURACAO, "Estacionamento por configurar: falta parking."
                    + nome + " em " + FICHEIRO + ".", null);
        }
        return valor.trim();
    }
}
