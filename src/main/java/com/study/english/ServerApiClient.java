package com.study.english;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;

public class ServerApiClient {
    private final String baseUrl;
    private final HttpClient httpClient;

    public ServerApiClient(String host, int port) {
        this.baseUrl = String.format("http://%s:%d/api", host, port);
        this.httpClient = HttpClient.newHttpClient();
    }

    public String fetchPhonetic(String text) throws Exception {
        String encoded = java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8);
        URI uri = URI.create(baseUrl + "/phonetic?text=" + encoded);
        HttpRequest request = HttpRequest.newBuilder(uri).GET().header("Accept", "application/json").build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 200) {
            return JsonHelper.extractValue(response.body(), "phonetic");
        }
        throw new IllegalStateException("Server trả về mã " + response.statusCode());
    }

    public String checkPronunciation(String text, byte[] wavData) throws Exception {
        String audioBase64 = Base64.getEncoder().encodeToString(wavData);
        String payload = String.format("{\"text\":\"%s\",\"audioBase64\":\"%s\"}",
                JsonHelper.escape(text), JsonHelper.escape(audioBase64));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/check"))
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 200) {
            String score = JsonHelper.extractValue(response.body(), "score");
            String message = JsonHelper.extractValue(response.body(), "message");
            return "Điểm: " + score + "\nPhản hồi: " + message;
        }
        throw new IllegalStateException("Server trả về mã " + response.statusCode());
    }
}

class JsonHelper {
    public static String extractValue(String json, String key) {
        String needle = "\"" + key + "\"\s*:\s*\"";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(needle + "(.*?)\"").matcher(json);
        return matcher.find() ? matcher.group(1) : "";
    }

    public static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }
}
