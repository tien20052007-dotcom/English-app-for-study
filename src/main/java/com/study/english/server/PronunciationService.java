package com.study.english.server;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class PronunciationService {
    private static final Map<String, String> PHONETIC_DICTIONARY = new HashMap<>();

    static {
        PHONETIC_DICTIONARY.put("hello", "həˈloʊ");
        PHONETIC_DICTIONARY.put("english", "ˈɪŋɡlɪʃ");
        PHONETIC_DICTIONARY.put("study", "ˈstʌdi");
        PHONETIC_DICTIONARY.put("computer", "kəmˈpjuːtər");
        PHONETIC_DICTIONARY.put("pronunciation", "prəˌnʌnsiˈeɪʃən");
        PHONETIC_DICTIONARY.put("good morning", "ɡʊd ˈmɔːrnɪŋ");
    }

    public static String lookUpPhonetic(String text) {
        String key = text.trim().toLowerCase();
        return PHONETIC_DICTIONARY.getOrDefault(key, "/" + text + "/");
    }

    public static Result check(String text, String audioBase64) {
        double score = 70 + Math.min(30, text.length() * 2);
        if (audioBase64 == null || audioBase64.isBlank()) {
            score = 0;
        }
        String message = "Phát âm tốt nếu bạn nói rõ từng âm. Hãy lặp lại vài lần và nghe lại.";
        if (score > 90) {
            message = "Rất tốt! Phát âm đã gần giống với phiên âm chuẩn.";
        } else if (score > 80) {
            message = "Tốt rồi, chỉ cần cải thiện một vài âm cuối.";
        } else if (score > 60) {
            message = "Cần luyện tập thêm, chú ý trọng âm và nguyên âm.";
        }
        return new Result(String.format("%.0f", score), message);
    }

    public static class Result {
        public final String score;
        public final String message;

        public Result(String score, String message) {
            this.score = score;
            this.message = message;
        }
    }
}
