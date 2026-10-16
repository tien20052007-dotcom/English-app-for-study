package com.study.english.speech;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A long-lived powershell.exe process running a line-based command loop.
 * Used to reach the Windows speech engine (System.Speech) without native Java bindings.
 * Every request is one line in, one "OK|..." or "ERR|..." line out; payloads are base64.
 */
public class PowerShellWorker {
    private static final String EOF = "\u0000EOF";
    private static final List<PowerShellWorker> ALL = new CopyOnWriteArrayList<>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> ALL.forEach(PowerShellWorker::destroy)));
    }

    private final String name;
    private final String script;
    private Process process;
    private BufferedWriter stdin;
    private BlockingQueue<String> lines;

    public PowerShellWorker(String name, String script) {
        this.name = name;
        this.script = script;
        ALL.add(this);
    }

    public static boolean isAvailable() {
        return System.getProperty("os.name", "").toLowerCase().startsWith("windows");
    }

    public static String loadScript(String fileName) {
        String path = "/com/study/english/speech/" + fileName;
        try (InputStream in = PowerShellWorker.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Không tìm thấy " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String encode(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    public static String decode(String base64) {
        return new String(Base64.getDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
    }

    /** Sends one command and returns the payload after "OK|". */
    public synchronized String request(String command, Duration timeout) throws IOException {
        if (!isAvailable()) {
            throw new IOException("Tính năng giọng nói cần Windows (System.Speech).");
        }
        ensureStarted();
        try {
            stdin.write(command);
            stdin.write("\n");
            stdin.flush();
        } catch (IOException e) {
            destroy();
            throw new IOException(name + ": không gửi được lệnh (" + e.getMessage() + ")", e);
        }
        String line = awaitLine(timeout);
        if (line.startsWith("ERR|")) {
            throw new IOException(decode(line.substring(4)));
        }
        return line.startsWith("OK|") ? line.substring(3) : "";
    }

    private void ensureStarted() throws IOException {
        if (process != null && process.isAlive()) return;
        destroy();
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile",
                "-NonInteractive", "-ExecutionPolicy", "Bypass", "-OutputFormat", "Text",
                "-EncodedCommand", encoded);
        builder.redirectError(ProcessBuilder.Redirect.INHERIT);
        Process started = builder.start();
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(started.getInputStream(), StandardCharsets.US_ASCII))) {
                String l;
                while ((l = r.readLine()) != null) queue.add(l.trim());
            } catch (IOException ignored) {
                // process ended
            }
            queue.add(EOF);
        }, name + "-reader");
        reader.setDaemon(true);
        reader.start();

        process = started;
        lines = queue;
        stdin = new BufferedWriter(new OutputStreamWriter(started.getOutputStream(), StandardCharsets.US_ASCII));
        String ready = awaitLine(Duration.ofSeconds(40));
        if (!"READY".equals(ready)) {
            destroy();
            throw new IOException(name + ": PowerShell không khởi động được");
        }
    }

    private String awaitLine(Duration timeout) throws IOException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                destroy();
                throw new IOException(name + ": hết thời gian chờ phản hồi");
            }
            String line;
            try {
                line = lines.poll(remaining, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(name + ": bị gián đoạn", e);
            }
            if (line == null) continue;
            if (EOF.equals(line)) {
                destroy();
                throw new IOException(name + ": tiến trình PowerShell đã dừng");
            }
            if (line.equals("READY") || line.startsWith("OK|") || line.startsWith("ERR|")) {
                return line;
            }
            // Anything else is stray console output; ignore it.
        }
    }

    public synchronized void destroy() {
        if (process != null) {
            process.destroyForcibly();
            process = null;
        }
    }
}
