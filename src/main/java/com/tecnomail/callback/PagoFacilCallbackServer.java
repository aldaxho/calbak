package com.tecnomail.callback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.concurrent.Executors;

public final class PagoFacilCallbackServer {
    private static final String CALLBACK_PATH = "/callback/pagofacil";
    private static final String PENDIENTES_PATH = "/callback/pagofacil/pendientes";

    private final Config config;
    private final CallbackDAO callbackDAO;
    private final ObjectMapper objectMapper;

    public PagoFacilCallbackServer(Config config, CallbackDAO callbackDAO) {
        this.config = config;
        this.callbackDAO = callbackDAO;
        this.objectMapper = new ObjectMapper()
                .findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(config.callbackPort()), 0);
        server.createContext(CALLBACK_PATH, this::handle);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("Callback PagoFacil escuchando en puerto " + config.callbackPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);

            if (CALLBACK_PATH.equals(path) && "GET".equals(method)) {
                sendText(exchange, 200, "Callback PagoFacil activo");
                return;
            }

            if (CALLBACK_PATH.equals(path) && "POST".equals(method)) {
                handleCallbackPost(exchange);
                return;
            }

            if (PENDIENTES_PATH.equals(path) && "GET".equals(method)) {
                handlePendientesGet(exchange);
                return;
            }

            if (path.startsWith(PENDIENTES_PATH + "/") && path.endsWith("/procesado") && "POST".equals(method)) {
                handleMarcarProcesado(exchange, path);
                return;
            }

            sendText(exchange, 404, "No encontrado");
        } catch (Exception e) {
            e.printStackTrace();
            if (!exchange.getResponseHeaders().containsKey("Content-Type")) {
                sendText(exchange, 500, "Error interno");
            }
        } finally {
            exchange.close();
        }
    }

    private void handleCallbackPost(HttpExchange exchange) throws IOException, SQLException {
        String payload = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        System.out.println("Callback PagoFacil recibido: " + payload);

        JsonNode json = objectMapper.readTree(payload);
        String transaccion = findText(json, "pagofacilTransactionId", "transactionId", "transaction_id", "idTransaction");
        String estado = findText(json, "status", "state", "estado", "transactionStatus");
        String mensaje = findText(json, "message", "mensaje", "detail", "error");

        int callbackId = callbackDAO.guardarCallback(transaccion, estado, mensaje, payload);
        System.out.println("Callback guardado con id " + callbackId + ", transaccion=" + transaccion + ", estado=" + estado);

        if (transaccion != null && esPagoConfirmado(estado)) {
            int actualizadas = callbackDAO.marcarNotaVentaComoPagada(transaccion);
            System.out.println("Notas de venta actualizadas como pagada: " + actualizadas);
        }

        sendText(exchange, 200, "OK");
    }

    private void handlePendientesGet(HttpExchange exchange) throws IOException, SQLException {
        byte[] response = objectMapper.writeValueAsBytes(callbackDAO.listarPendientes());
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(200, response.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }

    private void handleMarcarProcesado(HttpExchange exchange, String path) throws IOException, SQLException {
        String idText = path.substring((PENDIENTES_PATH + "/").length(), path.length() - "/procesado".length());
        int id;
        try {
            id = Integer.parseInt(idText);
        } catch (NumberFormatException e) {
            sendText(exchange, 400, "Id invalido");
            return;
        }

        int actualizados = callbackDAO.marcarProcesado(id);
        if (actualizados == 0) {
            sendText(exchange, 404, "Callback no encontrado");
            return;
        }
        sendText(exchange, 200, "OK");
    }

    private static String findText(JsonNode json, String... possibleFields) {
        for (String field : possibleFields) {
            JsonNode value = json.findValue(field);
            if (value != null && !value.isNull()) {
                if (value.isTextual()) {
                    String text = value.asText();
                    return text == null || text.isBlank() ? null : text.trim();
                }
                return value.asText();
            }
        }
        return null;
    }

    private static boolean esPagoConfirmado(String estado) {
        if (estado == null) {
            return false;
        }
        String normalized = Normalizer.normalize(estado.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return "1".equals(normalized)
                || normalized.contains("pagad")
                || normalized.contains("aprob")
                || normalized.contains("confirm")
                || normalized.contains("complet")
                || normalized.contains("success");
    }

    private static void sendText(HttpExchange exchange, int statusCode, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(statusCode, response.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }
}
