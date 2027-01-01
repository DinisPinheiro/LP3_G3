package com.hotel4you.hotel4you.API;

import com.hotel4you.hotel4you.API.ParkingApiException.Motivo;
import com.hotel4you.hotel4you.Model.estacionamento.Ticket;
import com.hotel4you.hotel4you.Model.estacionamento.TicketComQr;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O cliente HTTP contra um pequeno servidor local que devolve respostas iguais às da API real. */
class ParkingApiHttpTest {

    private static final UUID ID = UUID.fromString("545626e0-6f96-4166-86db-ea411c689d14");
    private static final String DADOS = "\"ClientId\":\"1\",\"StartDate\":\"2027-02-10T14:00:00\","
            + "\"EndDate\":\"2027-02-12T12:00:00\",\"ParkingSpot\":\"P02\",\"Active\":true";

    private final List<String> pedidos = new CopyOnWriteArrayList<>();
    private ServerSocket servidor;

    /** Arranca o servidor; com {@code corpo == null} nunca responde (para testar o tempo excedido). */
    private ParkingApiHttp api(int codigo, String corpo) throws IOException {
        servidor = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            try (Socket s = servidor.accept()) {
                byte[] buffer = new byte[8192];
                int lidos = s.getInputStream().read(buffer);
                pedidos.add(new String(buffer, 0, Math.max(lidos, 0), StandardCharsets.UTF_8));
                if (corpo == null) {
                    Thread.sleep(3000);
                    return;
                }
                byte[] dados = corpo.getBytes(StandardCharsets.UTF_8);
                s.getOutputStream().write(("HTTP/1.1 " + codigo + " X\r\nContent-Length: " + dados.length
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                s.getOutputStream().write(dados);
                s.getOutputStream().flush();
            } catch (IOException | InterruptedException e) {
                // o servidor foi fechado no fim do teste
            }
        });
        t.setDaemon(true);
        t.start();
        String url = "http://localhost:" + servidor.getLocalPort() + "/api/";
        return new ParkingApiHttp(() -> new ConfiguracaoParking(url, "u", "p", Duration.ofSeconds(1)));
    }

    @AfterEach
    void fechar() throws IOException {
        if (servidor != null) {
            servidor.close();
        }
    }

    @Test
    void leTicketComQrEEnviaBasicAuth() throws IOException {
        TicketComQr r = api(200, "{\"Status\":\"OK\",\"TicketInfo\":[{" + DADOS
                + "}],\"TicketQR\":\"data:image/bmp;base64,AQID\"}").consultarTicket(ID);

        assertEquals("P02", r.ticket().lugar());
        assertEquals(LocalDateTime.of(2027, 2, 10, 14, 0), r.ticket().inicio());
        assertArrayEquals(new byte[] {1, 2, 3}, r.qr());
        assertTrue(pedidos.get(0).startsWith("GET /api/ticket/" + ID));
        assertTrue(pedidos.get(0).contains("Basic " + Base64.getEncoder().encodeToString("u:p".getBytes())));
    }

    @Test
    void leListaDeLugares() throws IOException {
        var lugares = api(200, "{\"Status\":\"OK\",\"Parking\":[{\"ParkingSpot\":\"P01\",\"Price\":9.99,"
                + "\"Indoor\":true,\"Occupied\":false}]}").listarLugares();

        assertEquals("9.99", lugares.get(0).preco().toString());
    }

    @Test
    void criaTicket() throws IOException {
        Ticket novo = new Ticket(null, "1", "AA-00-AA", LocalDateTime.of(2027, 2, 10, 14, 0),
                LocalDateTime.of(2027, 2, 12, 12, 0), "P02", true);

        TicketComQr r = api(201, "{\"Status\":\"OK\",\"TicketId\":\"" + ID
                + "\",\"TicketQR\":\"data:image/bmp;base64,AQID\"}").criarTicket(novo);

        assertEquals(ID, r.ticket().id());
        assertTrue(pedidos.get(0).startsWith("POST /api/ticket/"));
    }

    @Test
    void erro401() throws IOException {
        ParkingApiHttp api = api(401, "");
        var erro = assertThrows(ParkingApiException.class, api::listarLugares);
        assertEquals(Motivo.AUTENTICACAO, erro.getMotivo());
    }

    @Test
    void pedidoRecusadoTrazAMensagemDaApi() throws IOException {
        ParkingApiHttp api = api(406, "{\"Message\":\"Ticket cannot be deleted\"}");
        var erro = assertThrows(ParkingApiException.class, () -> api.eliminarTicket(ID));
        assertEquals(Motivo.RECUSADO, erro.getMotivo());
        assertTrue(erro.getMessage().contains("Ticket cannot be deleted"));
    }

    @Test
    void tempoExcedido() throws IOException {
        ParkingApiHttp api = api(200, null);
        var erro = assertThrows(ParkingApiException.class, api::listarTickets);
        assertEquals(Motivo.TEMPO_EXCEDIDO, erro.getMotivo());
    }

    @Test
    void apiIndisponivel() throws IOException {
        ParkingApiHttp api = api(503, "");
        var erro = assertThrows(ParkingApiException.class, api::listarTickets);
        assertEquals(Motivo.INDISPONIVEL, erro.getMotivo());
    }
}
