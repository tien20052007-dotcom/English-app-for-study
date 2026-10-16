package com.study.english.server;

import com.study.english.data.LearningContent;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Word lookup: the app's own vocabulary first, then the free online dictionary (dictionaryapi.dev). */
public class LookupService {

    public record Entry(String text, String phonetic, String type, String meaningVi,
                        String definitionEn, String example, String exampleVi, String source) {}

    private static final Map<String, String> EXTRA_PHONETICS = new HashMap<>();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    static {
        EXTRA_PHONETICS.put("english", "/ˈɪŋɡlɪʃ/");
        EXTRA_PHONETICS.put("study", "/ˈstʌdi/");
        EXTRA_PHONETICS.put("computer", "/kəmˈpjuːtər/");
        EXTRA_PHONETICS.put("pronunciation", "/prəˌnʌnsiˈeɪʃən/");
        EXTRA_PHONETICS.put("good morning", "/ɡʊd ˈmɔːrnɪŋ/");
    }

    public static Entry lookup(String text) {
        String key = text.trim().toLowerCase();
        Optional<LearningContent.VocabWord> local = LearningContent.get().findWord(key);
        if (local.isPresent()) {
            LearningContent.VocabWord w = local.get();
            return new Entry(w.word(), w.ipa(), w.type(), w.meaningVi(), "", w.example(), w.exampleVi(),
                    "Bộ từ vựng: " + topicName(w.topicId()));
        }
        Entry online = lookupOnline(key);
        if (online != null) return online;
        return new Entry(text.trim(), EXTRA_PHONETICS.getOrDefault(key, ""), "", "", "", "", "",
                "Không tìm thấy trong từ điển");
    }

    /** Kept for the connection test and older clients. */
    public static String lookUpPhonetic(String text) {
        Entry entry = lookup(text);
        return entry.phonetic().isEmpty() ? "/" + text + "/" : entry.phonetic();
    }

    private static Entry lookupOnline(String key) {
        if (key.isEmpty() || key.contains(" ") && key.split(" ").length > 3) return null;
        try {
            URI uri = URI.create("https://api.dictionaryapi.dev/api/v2/entries/en/"
                    + URLEncoder.encode(key, StandardCharsets.UTF_8).replace("+", "%20"));
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(6)).GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            String body = response.body();
            String phonetic = first(body, "\"phonetic\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
            if (phonetic.isEmpty()) phonetic = first(body, "\"text\"\\s*:\\s*\"(/(?:\\\\.|[^\"\\\\])*/)\"");
            String type = first(body, "\"partOfSpeech\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
            String definition = first(body, "\"definition\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
            String example = first(body, "\"example\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
            return new Entry(key, phonetic, type, "", definition, example, "", "dictionaryapi.dev");
        } catch (Exception e) {
            return null;
        }
    }

    private static String first(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        return m.find() ? ServerMain.unescape(m.group(1)) : "";
    }

    private static String topicName(String topicId) {
        return LearningContent.get().topics().stream().filter(t -> t.id().equals(topicId))
                .map(LearningContent.Topic::nameVi).findFirst().orElse(topicId);
    }
}
