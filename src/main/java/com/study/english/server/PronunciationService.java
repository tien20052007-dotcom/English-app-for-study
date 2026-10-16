package com.study.english.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Scores a learner's recording against the sentence they were asked to say. */
public class PronunciationService {

    /** A target word as shown to the learner, plus the form handed to the recognizer. */
    record Token(String display, String normalized) {}

    public static class Result {
        public final String score;
        public final String message;
        public final String heard;
        /** "word~score|word~score" in sentence order. */
        public final String words;

        public Result(String score, String message, String heard, String words) {
            this.score = score;
            this.message = message;
            this.heard = heard;
            this.words = words;
        }
    }

    public static Result check(String text, byte[] wav) throws IOException {
        if (!SpeechRecognizer.isSupported()) {
            throw new IOException("Chấm phát âm cần Windows có bộ nhận dạng giọng nói tiếng Anh (en-US).");
        }
        List<Token> tokens = tokenize(text);
        if (tokens.isEmpty()) {
            throw new IOException("Câu cần đọc không có từ tiếng Anh nào.");
        }
        String phrase = tokens.stream().map(Token::normalized).collect(Collectors.joining(" "));
        List<SpeechRecognizer.Segment> segments = SpeechRecognizer.recognize(wav, phrase);

        if (segments.isEmpty()) {
            return new Result("0", "Máy chưa nghe được giọng nói. Hãy nói to, rõ và để micro gần miệng hơn.",
                    "", encodeWords(tokens, new double[tokens.size()]));
        }

        String heard = segments.stream().map(SpeechRecognizer.Segment::text)
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" "));
        double[] confidence = new double[tokens.size()];
        SpeechRecognizer.Segment target = segments.stream()
                .filter(SpeechRecognizer.Segment::matchedTarget).findFirst().orElse(null);
        boolean matchedPhrase = target != null;
        if (matchedPhrase) {
            alignConfidences(tokens, target.words(), confidence);
        } else {
            // Recognizer preferred free dictation: credit only the target words it actually heard.
            List<String> heardWords = new ArrayList<>();
            for (SpeechRecognizer.Segment s : segments) {
                for (SpeechRecognizer.WordConfidence w : s.words()) heardWords.add(normalize(w.word()));
            }
            boolean[] matched = lcsMatch(tokens, heardWords);
            for (int i = 0; i < tokens.size(); i++) confidence[i] = matched[i] ? 0.5 : 0.0;
        }

        double[] wordScores = new double[tokens.size()];
        double total = 0;
        for (int i = 0; i < tokens.size(); i++) {
            wordScores[i] = wordScore(confidence[i]);
            total += wordScores[i];
        }
        int score = (int) Math.round(total / tokens.size());
        return new Result(String.valueOf(score), buildMessage(score, tokens, wordScores, matchedPhrase),
                matchedPhrase ? "" : heard, encodeWords(tokens, wordScores));
    }

    public static String transcribe(byte[] wav) throws IOException {
        if (!SpeechRecognizer.isSupported()) {
            throw new IOException("Nhận dạng giọng nói cần Windows (en-US).");
        }
        return SpeechRecognizer.recognize(wav, "").stream().map(SpeechRecognizer.Segment::text)
                .filter(s -> !s.isBlank()).collect(Collectors.joining(" "));
    }

    /** Maps recognizer confidence to 0..100; clear speech from real microphones sits around 0.6–0.95. */
    static double wordScore(double confidence) {
        return Math.max(0, Math.min(1, (confidence - 0.10) / 0.60)) * 100;
    }

    static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        String spaced = text.replace('-', ' ').replace('—', ' ').replace('–', ' ').trim();
        if (spaced.isEmpty()) return tokens;
        for (String raw : spaced.split("\\s+")) {
            String norm = normalize(raw);
            if (!norm.isEmpty()) {
                tokens.add(new Token(raw.replaceAll("[\"|~]", ""), norm));
            }
        }
        return tokens;
    }

    static String normalize(String word) {
        String w = word.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[^a-z0-9']", "");
        return w.replaceAll("^'+|'+$", "");
    }

    private static void alignConfidences(List<Token> tokens, List<SpeechRecognizer.WordConfidence> words,
                                         double[] out) {
        if (words.size() == tokens.size()) {
            for (int i = 0; i < tokens.size(); i++) out[i] = words.get(i).confidence();
            return;
        }
        int j = 0;
        for (int i = 0; i < tokens.size(); i++) {
            for (int k = j; k < words.size(); k++) {
                if (normalize(words.get(k).word()).equals(tokens.get(i).normalized())) {
                    out[i] = words.get(k).confidence();
                    j = k + 1;
                    break;
                }
            }
        }
    }

    private static boolean[] lcsMatch(List<Token> tokens, List<String> heard) {
        int n = tokens.size(), m = heard.size();
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                dp[i][j] = tokens.get(i).normalized().equals(heard.get(j))
                        ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        boolean[] matched = new boolean[n];
        int i = 0, j = 0;
        while (i < n && j < m) {
            if (tokens.get(i).normalized().equals(heard.get(j))) { matched[i] = true; i++; j++; }
            else if (dp[i + 1][j] >= dp[i][j + 1]) i++;
            else j++;
        }
        return matched;
    }

    private static String buildMessage(int score, List<Token> tokens, double[] wordScores, boolean matchedPhrase) {
        List<String> weak = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            if (wordScores[i] < 60) weak.add(tokens.get(i).normalized());
        }
        String message;
        if (score >= 85) message = "Xuất sắc! Phát âm rất rõ ràng.";
        else if (score >= 70) message = "Tốt! Chú ý thêm các từ tô màu cam/đỏ.";
        else if (score >= 50) message = "Khá. Nghe mẫu (Nghe chậm) rồi luyện lại các từ màu đỏ.";
        else message = "Chưa đúng lắm. Hãy nghe chậm từng từ, rồi đọc lại to và rõ.";
        if (!matchedPhrase && tokens.size() > 1) {
            message += " Máy nghe ra một câu khác — cố gắng đọc liền mạch, không ngắt quãng dài.";
        }
        if (!weak.isEmpty() && weak.size() < tokens.size()) {
            message += " Cần luyện: " + String.join(", ", weak) + ".";
        }
        return message;
    }

    private static String encodeWords(List<Token> tokens, double[] scores) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            parts.add(tokens.get(i).display() + "~" + Math.round(scores[i]));
        }
        return String.join("|", parts);
    }
}
