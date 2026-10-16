package com.study.english;

import com.study.english.speech.PowerShellWorker;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Reads English text aloud with the Windows speech synthesizer.
 * (The old WebView/speechSynthesis approach crashed the JVM natively on Java 26.)
 */
public final class TextToSpeechHelper {
    public enum Voice { FEMALE("Female"), MALE("Male");
        final String code;
        Voice(String code) { this.code = code; }
    }

    public static final int NORMAL_RATE = 0;
    public static final int SLOW_RATE = -4;

    private static final PowerShellWorker WORKER =
            new PowerShellWorker("tts", PowerShellWorker.loadScript("tts.ps1"));
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tts");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicLong GENERATION = new AtomicLong();

    private TextToSpeechHelper() {}

    public static void warmUp() {
        EXECUTOR.submit(() -> {
            try { WORKER.request("PING", Duration.ofSeconds(40)); }
            catch (Exception ex) { System.err.println("TTS warm-up: " + ex.getMessage()); }
        });
    }

    public static void speak(String text) {
        speak(text, NORMAL_RATE, Voice.FEMALE);
    }

    public static void speakSlow(String text) {
        speak(text, SLOW_RATE, Voice.FEMALE);
    }

    /** Starts speaking (cancelling anything already playing); completes when speech ends or is cancelled. */
    public static CompletableFuture<Void> speak(String text, int rate, Voice voice) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        if (text == null || text.isBlank()) {
            done.complete(null);
            return done;
        }
        long generation = GENERATION.incrementAndGet();
        EXECUTOR.submit(() -> {
            try {
                if (GENERATION.get() != generation) { done.complete(null); return; }
                WORKER.request("SPEAK|" + rate + "|" + voice.code + "|" + PowerShellWorker.encode(text),
                        Duration.ofSeconds(40));
                long deadline = System.currentTimeMillis() + 15_000 + text.length() * 150L;
                while (GENERATION.get() == generation && System.currentTimeMillis() < deadline) {
                    if ("1".equals(WORKER.request("DONE", Duration.ofSeconds(5)))) break;
                    Thread.sleep(100);
                }
                done.complete(null);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                done.complete(null);
            } catch (Exception ex) {
                System.err.println("TTS lỗi: " + ex.getMessage());
                done.completeExceptionally(ex);
            }
        });
        return done;
    }

    public static void stop() {
        GENERATION.incrementAndGet();
        EXECUTOR.submit(() -> {
            try { WORKER.request("STOP", Duration.ofSeconds(5)); }
            catch (Exception ignored) { }
        });
    }
}
