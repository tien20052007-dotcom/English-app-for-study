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
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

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
                server.setExecutor(Executors.newFixedThreadPool(4, r -> {
                    Thread t = new Thread(r, "server-worker");
                    t.setDaemon(true);
                    return t;
                }));
                server.start();
                SpeechRecognizer.warmUpAsync();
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
        server.createContext("/api/lookup", new LookupHandler());
        server.createContext("/api/check", new CheckHandler());
        server.createContext("/api/transcribe", new TranscribeHandler());
        server.createContext("/api/ping", exchange -> sendJson(exchange, 200, "{\"status\":\"ok\"}"));
    }

    private static class PhoneticHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Phương thức không hợp lệ");
                return;
            }
            String text = parseQuery(exchange.getRequestURI().getRawQuery()).get("text");
            if (text == null || text.isBlank()) {
                sendError(exchange, 400, "Thiếu tham số text");
                return;
            }
            String phonetic = LookupService.lookUpPhonetic(text);
            sendJson(exchange, 200, json("text", text, "phonetic", phonetic));
        }
    }

    private static class LookupHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String text = parseQuery(exchange.getRequestURI().getRawQuery()).get("text");
            if (text == null || text.isBlank()) {
                sendError(exchange, 400, "Thiếu tham số text");
                return;
            }
            LookupService.Entry e = LookupService.lookup(text);
            sendJson(exchange, 200, json("text", e.text(), "phonetic", e.phonetic(), "type", e.type(),
                    "meaningVi", e.meaningVi(), "definitionEn", e.definitionEn(), "example", e.example(),
                    "exampleVi", e.exampleVi(), "source", e.source()));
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
            try {
                byte[] wav = Base64.getDecoder().decode(audioBase64);
                PronunciationService.Result r = PronunciationService.check(text, wav);
                sendJson(exchange, 200, json("score", r.score, "message", r.message,
                        "heard", r.heard, "words", r.words));
            } catch (Exception ex) {
                sendError(exchange, 500, "Không chấm được phát âm: " + ex.getMessage());
            }
        }
    }

    private static class TranscribeHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Phương thức không hợp lệ");
                return;
            }
            String audioBase64 = extractJsonField(readAll(exchange.getRequestBody()), "audioBase64");
            if (audioBase64 == null || audioBase64.isBlank()) {
                sendError(exchange, 400, "Thiếu audioBase64");
                return;
            }
            try {
                String text = PronunciationService.transcribe(Base64.getDecoder().decode(audioBase64));
                sendJson(exchange, 200, json("text", text));
            } catch (Exception ex) {
                sendError(exchange, 500, "Không nhận dạng được: " + ex.getMessage());
            }
        }
    }

    private static String json(String... keyValues) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append('"').append(keyValues[i]).append("\":\"")
              .append(escape(keyValues[i + 1] == null ? "" : keyValues[i + 1])).append('"');
        }
        return sb.append('}').toString();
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
        sendJson(exchange, statusCode, json("error", message));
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
        String regex = "\"" + key + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(json);
        return m.find() ? unescape(m.group(1)) : null;
    }

    static String escape(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (char c : value.toCharArray()) {
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> { }
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    static String unescape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) { sb.append(c); continue; }
            char n = value.charAt(++i);
            switch (n) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'u' -> {
                    if (i + 4 < value.length()) {
                        sb.append((char) Integer.parseInt(value.substring(i + 1, i + 5), 16));
                        i += 4;
                    }
                }
                default -> sb.append(n);
            }
        }
        return sb.toString();
    }
}
