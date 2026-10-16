package com.study.english.server;

import com.study.english.speech.PowerShellWorker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Thin wrapper around the Windows desktop speech recognizer (see recognizer.ps1). */
public final class SpeechRecognizer {

    public record WordConfidence(String word, double confidence) {}

    public record Segment(String grammar, String text, List<WordConfidence> words) {
        public boolean matchedTarget() { return "target".equals(grammar); }
    }

    private static final PowerShellWorker WORKER =
            new PowerShellWorker("recognizer", PowerShellWorker.loadScript("recognizer.ps1"));

    private SpeechRecognizer() {}

    public static boolean isSupported() {
        return PowerShellWorker.isAvailable();
    }

    public static void warmUpAsync() {
        if (!isSupported()) return;
        Thread thread = new Thread(() -> {
            try { WORKER.request("PING", Duration.ofSeconds(40)); }
            catch (IOException ex) { System.err.println("Recognizer warm-up: " + ex.getMessage()); }
        }, "recognizer-warmup");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Recognises a WAV recording. With a non-empty {@code expectedPhrase} the phrase competes with
     * free dictation, so the per-word confidences say how clearly each target word was pronounced.
     */
    public static List<Segment> recognize(byte[] wav, String expectedPhrase) throws IOException {
        Path file = Files.createTempFile("english-study-", ".wav");
        try {
            Files.write(file, wav);
            String payload = WORKER.request("RECOGNIZE|" + PowerShellWorker.encode(file.toString())
                    + "|" + PowerShellWorker.encode(expectedPhrase == null ? "" : expectedPhrase),
                    Duration.ofSeconds(60));
            return parse(PowerShellWorker.decode(payload));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static List<Segment> parse(String text) {
        List<Segment> segments = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (line.isBlank()) continue;
            String[] cols = line.split("\t", -1);
            List<WordConfidence> words = new ArrayList<>();
            if (cols.length > 2) {
                for (String pair : cols[2].trim().split(" ")) {
                    int eq = pair.lastIndexOf('=');
                    if (eq <= 0) continue;
                    try {
                        words.add(new WordConfidence(pair.substring(0, eq).toLowerCase(Locale.ROOT),
                                Double.parseDouble(pair.substring(eq + 1))));
                    } catch (NumberFormatException ignored) {
                        // skip malformed pair
                    }
                }
            }
            segments.add(new Segment(cols[0].trim(), cols.length > 1 ? cols[1].trim() : "", words));
        }
        return segments;
    }
}
