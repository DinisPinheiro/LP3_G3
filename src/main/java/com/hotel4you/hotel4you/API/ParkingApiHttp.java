package com.hotel4you.hotel4you.API;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.hotel4you.hotel4you.API.ParkingApiException.Motivo;
import com.hotel4you.hotel4you.Model.estacionamento.Lugar;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Única classe que fala com a API de estacionamento: {@code HttpClient} do Java, BasicAuth e Jackson. */
public class ParkingApiHttp implements ParkingApi {

    private static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");

    private final Supplier<ConfiguracaoParking> configuracao;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    /**
     * @param configuracao lida só no primeiro pedido, para a aplicação abrir mesmo sem configuração
     */
    public ParkingApiHttp(Supplier<ConfiguracaoParking> configuracao) {
        this.configuracao = configuracao;
    }

    @Override
    public List<Lugar> listarLugares() {
        List<Lugar> lugares = new ArrayList<>();
        for (JsonNode n : lista(pedir("GET", "park/", null), "Parking")) {
            lugares.add(new Lugar(texto(n, "ParkingSpot"), campo(n, "Price").decimalValue(),
                    campo(n, "Indoor").asBoolean(), campo(n, "Occupied").asBoolean()));
        }
        return lugares;
    }

    @Override
    public List<Ticket> listarTickets() {
        List<Ticket> tickets = new ArrayList<>();
        for (JsonNode n : lista(pedir("GET", "ticket/", null), "Tickets")) {
            tickets.add(ler(n, uuid(texto(n, "Id")), texto(n, "LicencePlate")));
        }
        return tickets;
    }

    @Override
    public TicketComQr consultarTicket(UUID id) {
        JsonNode resposta = pedir("GET", "ticket/" + id, null);
        JsonNode info = lista(resposta, "TicketInfo").get(0);
        if (info == null) {
            throw invalida("o ticket " + id + " não veio na resposta", null);
        }
        return new TicketComQr(ler(info, id, null), qr(resposta));
    }

    @Override
    public TicketComQr criarTicket(Ticket t) {
        JsonNode resposta = pedir("POST", "ticket/", corpo(t));
        UUID id = uuid(texto(resposta, "TicketId"));
        return new TicketComQr(new Ticket(id, t.clienteId(), t.matricula(), t.inicio(), t.fim(), t.lugar(),
                t.ativo()), qr(resposta));
    }

    @Override
    public void atualizarTicket(Ticket t) {
        pedir("PUT", "ticket/" + t.id(), corpo(t));
    }

    @Override
    public void eliminarTicket(UUID id) {
        pedir("DELETE", "ticket/" + id, null);
    }

    private JsonNode pedir(String metodo, String caminho, String corpo) {
        ConfiguracaoParking cfg = configuracao.get();
        String base = cfg.url().endsWith("/") ? cfg.url() : cfg.url() + "/";
        String credenciais = Base64.getEncoder()
                .encodeToString((cfg.utilizador() + ":" + cfg.password()).getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> resposta;
        try {
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(base + caminho))
                    .timeout(cfg.limite())
                    .header("Authorization", "Basic " + credenciais)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(corpo))
                    .build();
            resposta = http.send(pedido, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new ParkingApiException(Motivo.TEMPO_EXCEDIDO, "A API de estacionamento demorou demasiado.", e);
        } catch (IOException e) {
            throw new ParkingApiException(Motivo.INDISPONIVEL, "A API de estacionamento está indisponível.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ParkingApiException(Motivo.INDISPONIVEL, "O pedido ao estacionamento foi interrompido.", e);
        } catch (IllegalArgumentException e) {
            throw new ParkingApiException(Motivo.CONFIGURACAO, "O endereço da API não é válido.", e);
        }
        return interpretar(resposta.statusCode(), resposta.body());
    }

    private JsonNode interpretar(int codigo, String corpo) {
        if (codigo == 401) {
            throw new ParkingApiException(Motivo.AUTENTICACAO,
                    "A API de estacionamento recusou as credenciais (401).", null);
        }
        if (codigo >= 500) {
            throw new ParkingApiException(Motivo.INDISPONIVEL,
                    "A API de estacionamento está indisponível (" + codigo + ").", null);
        }
        JsonNode resposta;
        try {
            resposta = json.readTree(corpo);
        } catch (JsonProcessingException e) {
            resposta = null;
        }
        if (codigo < 200 || codigo >= 300) {
            String detalhe = resposta == null ? "" : resposta.path("Message").asText(resposta.asText(""));
            throw new ParkingApiException(Motivo.RECUSADO,
                    "A API de estacionamento recusou o pedido (" + codigo + "). " + detalhe, null);
        }
        if (resposta == null || !"OK".equals(resposta.path("Status").asText())) {
            throw invalida("resposta sem o estado OK", null);
        }
        return resposta;
    }

    private String corpo(Ticket t) {
        ObjectNode n = json.createObjectNode();
        n.put("ClientId", t.clienteId());
        n.put("LicencePlate", t.matricula());
        n.put("StartDate", t.inicio().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        n.put("EndDate", t.fim().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        n.put("ParkingSpot", t.lugar());
        n.put("Active", t.ativo());
        return n.toString();
    }

    private static Ticket ler(JsonNode n, UUID id, String matricula) {
        return new Ticket(id, texto(n, "ClientId"), matricula, data(texto(n, "StartDate")),
                data(texto(n, "EndDate")), texto(n, "ParkingSpot"), campo(n, "Active").asBoolean());
    }

    /** As datas vêm sem fuso (são de Lisboa); se vierem com fuso, são convertidas. */
    private static LocalDateTime data(String texto) {
        try {
            if (texto.endsWith("Z") || texto.matches(".*[+-]\\d\\d:\\d\\d$")) {
                return OffsetDateTime.parse(texto).atZoneSameInstant(LISBOA).toLocalDateTime();
            }
            return LocalDateTime.parse(texto);
        } catch (DateTimeParseException e) {
            throw invalida("data inválida: " + texto, e);
        }
    }

    private static byte[] qr(JsonNode resposta) {
        String dados = texto(resposta, "TicketQR");
        try {
            return Base64.getDecoder().decode(dados.substring(dados.indexOf(',') + 1));
        } catch (IllegalArgumentException e) {
            throw invalida("código QR inválido", e);
        }
    }

    private static UUID uuid(String texto) {
        try {
            return UUID.fromString(texto);
        } catch (IllegalArgumentException e) {
            throw invalida("ticket ID inválido", e);
        }
    }

    private static JsonNode lista(JsonNode n, String nome) {
        JsonNode valor = campo(n, nome);
        if (!valor.isArray()) {
            throw invalida(nome + " não é uma lista", null);
        }
        return valor;
    }

    private static String texto(JsonNode n, String nome) {
        return campo(n, nome).asText();
    }

    private static JsonNode campo(JsonNode n, String nome) {
        JsonNode valor = n.get(nome);
        if (valor == null || valor.isNull()) {
            throw invalida("falta o campo " + nome, null);
        }
        return valor;
    }

    private static ParkingApiException invalida(String detalhe, Throwable causa) {
        return new ParkingApiException(Motivo.RESPOSTA_INVALIDA,
                "Resposta inesperada da API de estacionamento: " + detalhe + ".", causa);
    }
}
