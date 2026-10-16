package com.study.english;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public class ServerApiClient {

    public record WordScore(String word, int score) {}

    public record PronunciationResult(int score, String message, String heard, List<WordScore> words) {}

    public record LookupResult(String text, String phonetic, String type, String meaningVi,
                               String definitionEn, String example, String exampleVi, String source) {}

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();

    private final String baseUrl;

    public ServerApiClient(String host, int port) {
        this.baseUrl = String.format("http://%s:%d/api", host, port);
    }

    public String fetchPhonetic(String text) throws Exception {
        String body = get("/phonetic?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
        return JsonHelper.extractValue(body, "phonetic");
    }

    public LookupResult lookup(String text) throws Exception {
        String body = get("/lookup?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
        return new LookupResult(JsonHelper.extractValue(body, "text"), JsonHelper.extractValue(body, "phonetic"),
                JsonHelper.extractValue(body, "type"), JsonHelper.extractValue(body, "meaningVi"),
                JsonHelper.extractValue(body, "definitionEn"), JsonHelper.extractValue(body, "example"),
                JsonHelper.extractValue(body, "exampleVi"), JsonHelper.extractValue(body, "source"));
    }

    public PronunciationResult checkPronunciation(String text, byte[] wavData) throws Exception {
        String payload = String.format("{\"text\":\"%s\",\"audioBase64\":\"%s\"}",
                JsonHelper.escape(text), Base64.getEncoder().encodeToString(wavData));
        String body = post("/check", payload);
        int score;
        try {
            score = Integer.parseInt(JsonHelper.extractValue(body, "score"));
        } catch (NumberFormatException e) {
            score = 0;
        }
        List<WordScore> words = new ArrayList<>();
        String encoded = JsonHelper.extractValue(body, "words");
        if (!encoded.isEmpty()) {
            for (String part : encoded.split("\\|")) {
                int sep = part.lastIndexOf('~');
                if (sep <= 0) continue;
                try {
                    words.add(new WordScore(part.substring(0, sep), Integer.parseInt(part.substring(sep + 1))));
                } catch (NumberFormatException ignored) {
                    // skip
                }
            }
        }
        return new PronunciationResult(score, JsonHelper.extractValue(body, "message"),
                JsonHelper.extractValue(body, "heard"), words);
    }

    public String transcribe(byte[] wavData) throws Exception {
        String payload = "{\"audioBase64\":\"" + Base64.getEncoder().encodeToString(wavData) + "\"}";
        return JsonHelper.extractValue(post("/transcribe", payload), "text");
    }

    private String get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(15)).GET().header("Accept", "application/json").build();
        return send(request);
    }

    private String post(String path, String payload) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .build();
        return send(request);
    }

    private String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 200) {
            return response.body();
        }
        String error = JsonHelper.extractValue(response.body(), "error");
        throw new IllegalStateException(error.isEmpty() ? "Server trả về mã " + response.statusCode() : error);
    }
}

class JsonHelper {
    public static String extractValue(String json, String key) {
        String regex = "\"" + key + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(regex).matcher(json);
        return matcher.find() ? unescape(matcher.group(1)) : "";
    }

    public static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static String unescape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) { sb.append(c); continue; }
            char n = value.charAt(++i);
            switch (n) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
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
