package com.study.english.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ServerMain {

    public static void main(String[] args) throws IOException {
        int port = 8080;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); }
            catch (NumberFormatException ignored) {}
        }
        startAndGetPort(port);
    }

    public static int startAndGetPort(int preferredPort) throws IOException {
        for (int port = preferredPort; port < preferredPort + 20; port++) {
            try {
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
                registerContexts(server);
                server.setExecutor(null);
                server.start();
                System.out.printf("Server khởi động tại http://127.0.0.1:%d/api%n", port);
                return port;
            } catch (BindException e) {
                System.err.printf("Cổng %d đang được dùng, thử cổng %d...%n", port, port + 1);
            }
        }
        throw new IOException("Không tìm được cổng trống trong khoảng "
                + preferredPort + " - " + (preferredPort + 19));
    }

    private static void registerContexts(HttpServer server) {
        server.createContext("/api/phonetic", new PhoneticHandler());
        server.createContext("/api/check", new CheckHandler());
        server.createContext("/api/ping", exchange -> {
            String body = "{\"status\":\"ok\"}";
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.getBytes(StandardCharsets.UTF_8).length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        });
    }

    private static class PhoneticHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Phương thức không hợp lệ");
                return;
            }
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            String text = query.get("text");
            if (text == null || text.isBlank()) {
                sendError(exchange, 400, "Thiếu tham số text");
                return;
            }
            String phonetic = PronunciationService.lookUpPhonetic(text);
            String response = String.format("{\"text\":\"%s\",\"phonetic\":\"%s\"}", escape(text), escape(phonetic));
            sendJson(exchange, 200, response);
        }
    }

    private static class CheckHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Phương thức không hợp lệ");
                return;
            }
            String body = readAll(exchange.getRequestBody());
            String text = extractJsonField(body, "text");
            String audioBase64 = extractJsonField(body, "audioBase64");
            if (text == null || text.isBlank() || audioBase64 == null || audioBase64.isBlank()) {
                sendError(exchange, 400, "Thiếu dữ liệu text hoặc audioBase64");
                return;
            }
            PronunciationService.Result result = PronunciationService.check(text, audioBase64);
            String response = String.format("{\"score\":\"%s\",\"message\":\"%s\"}",
                    escape(result.score), escape(result.message));
            sendJson(exchange, 200, response);
        }
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String body) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        sendJson(exchange, statusCode, String.format("{\"error\":\"%s\"}", escape(message)));
    }

    private static String readAll(InputStream input) throws IOException {
        return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return result;
        for (String part : rawQuery.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) result.put(urlDecode(pair[0]), urlDecode(pair[1]));
        }
        return result;
    }

    private static String urlDecode(String value) {
        try { return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8); }
        catch (Exception e) { return value; }
    }

    private static String extractJsonField(String json, String key) {
        String needle = "\"" + key + "\"\s*:\s*\"";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(needle + "(.*?)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                    .replace("\n", "\\n").replace("\r", "");
    }
}
