package com.study.english;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Microphone recorder with live level metering and automatic stop:
 * it ends by itself after the speaker goes quiet, so the learner only has to talk.
 * The result is trimmed of leading/trailing silence and normalised before scoring.
 */
public class AudioRecorder {

    public interface Listener {
        /** Input level 0..1, called from the capture thread. */
        void onLevel(double level);
        /** Recording ended on its own (silence or time limit), called from the capture thread. */
        void onAutoStop();
    }

    public record Recording(byte[] wav, double durationSeconds, double speechSeconds, double peak) {
        public boolean hasSpeech() { return speechSeconds >= 0.2; }
        public boolean tooQuiet() { return peak < 0.04; }
    }

    private static final float[] SAMPLE_RATES = {16000f, 22050f, 44100f, 48000f};
    private static final double CHUNK_SECONDS = 0.03;
    private static final double MAX_SECONDS = 15;
    private static final double SILENCE_STOP_SECONDS = 1.3;
    private static final double NO_SPEECH_TIMEOUT_SECONDS = 7;
    private static final double MIN_SPEECH_FOR_AUTOSTOP = 0.25;

    private final Object lock = new Object();
    private volatile boolean recording;
    private Thread captureThread;
    private AudioFormat format;
    private ByteArrayOutputStream pcm;

    public boolean isRecording() {
        return recording;
    }

    public void start(Listener listener) throws LineUnavailableException {
        synchronized (lock) {
            if (recording) {
                throw new IllegalStateException("Đang ghi âm.");
            }
            joinCaptureThread();
            TargetDataLine line = openLine();
            AudioFormat lineFormat = line.getFormat();
            ByteArrayOutputStream target = new ByteArrayOutputStream();
            format = lineFormat;
            pcm = target;
            recording = true;
            line.flush();
            line.start();
            captureThread = new Thread(() -> capture(line, lineFormat, target, listener), "AudioCaptureThread");
            captureThread.setDaemon(true);
            captureThread.start();
        }
    }

    /** Stops (if still running) and returns the processed recording. */
    public Recording stop() throws IOException {
        Thread thread;
        ByteArrayOutputStream out;
        AudioFormat fmt;
        synchronized (lock) {
            recording = false;
            joinCaptureThread();
            thread = captureThread;
            out = pcm;
            fmt = format;
        }
        if (thread == null || out == null) {
            return new Recording(new byte[0], 0, 0, 0);
        }
        byte[] raw;
        synchronized (out) {
            raw = out.toByteArray();
        }
        return process(raw, fmt);
    }

    /** Stops without returning anything (e.g. the user switched screens). */
    public void cancel() {
        synchronized (lock) {
            recording = false;
            joinCaptureThread();
        }
    }

    private void joinCaptureThread() {
        Thread thread = captureThread;
        if (thread != null && thread != Thread.currentThread() && thread.isAlive()) {
            try {
                thread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private TargetDataLine openLine() throws LineUnavailableException {
        LineUnavailableException last = null;
        for (float rate : SAMPLE_RATES) {
            AudioFormat candidate = new AudioFormat(rate, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, candidate);
            if (!AudioSystem.isLineSupported(info)) continue;
            try {
                TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info);
                line.open(candidate, (int) (rate * 0.5) * 2);
                return line;
            } catch (LineUnavailableException e) {
                last = e;
            } catch (IllegalArgumentException e) {
                last = new LineUnavailableException(e.getMessage());
            }
        }
        if (last != null) throw last;
        throw new LineUnavailableException("Không tìm thấy micro. Kiểm tra micro đã cắm và Windows cho phép ứng dụng dùng micro.");
    }

    private void capture(TargetDataLine line, AudioFormat fmt, ByteArrayOutputStream out, Listener listener) {
        int chunkBytes = (int) (fmt.getSampleRate() * CHUNK_SECONDS) * 2;
        byte[] buffer = new byte[chunkBytes];
        double elapsed = 0;
        double speech = 0;
        double silenceAfterSpeech = 0;
        double noise = -1;
        try {
            while (recording) {
                int n = line.read(buffer, 0, buffer.length);
                if (n <= 0) continue;
                synchronized (out) {
                    out.write(buffer, 0, n);
                }
                double seconds = n / 2.0 / fmt.getSampleRate();
                elapsed += seconds;
                double rms = rms(buffer, n);
                // Noise floor follows quiet input immediately and loud input only slowly.
                noise = noise < 0 ? rms : (rms < noise ? rms : noise + (rms - noise) * 0.01);
                boolean voiced = rms > Math.max(0.012, noise * 3);
                if (voiced) {
                    speech += seconds;
                    silenceAfterSpeech = 0;
                } else if (speech > 0) {
                    silenceAfterSpeech += seconds;
                }
                if (listener != null) listener.onLevel(Math.min(1.0, Math.sqrt(rms) * 1.8));

                boolean autoStop = elapsed >= MAX_SECONDS
                        || (speech >= MIN_SPEECH_FOR_AUTOSTOP && silenceAfterSpeech >= SILENCE_STOP_SECONDS)
                        || (speech < MIN_SPEECH_FOR_AUTOSTOP && elapsed >= NO_SPEECH_TIMEOUT_SECONDS);
                if (autoStop && recording) {
                    recording = false;
                    if (listener != null) listener.onAutoStop();
                }
            }
        } finally {
            line.stop();
            line.close();
            if (listener != null) listener.onLevel(0);
        }
    }

    // ── Post-processing ───────────────────────────────────────────────

    private Recording process(byte[] raw, AudioFormat fmt) throws IOException {
        float rate = fmt.getSampleRate();
        short[] samples = toSamples(raw);
        double duration = samples.length / (double) rate;
        if (samples.length == 0) {
            return new Recording(toWav(raw, fmt), 0, 0, 0);
        }

        int frame = Math.max(1, (int) (rate * 0.02));
        int frames = (samples.length + frame - 1) / frame;
        double[] frameRms = new double[frames];
        double peak = 0;
        for (int f = 0; f < frames; f++) {
            double sum = 0;
            int start = f * frame, end = Math.min(samples.length, start + frame);
            for (int i = start; i < end; i++) {
                double v = samples[i] / 32768.0;
                sum += v * v;
                peak = Math.max(peak, Math.abs(v));
            }
            frameRms[f] = Math.sqrt(sum / (end - start));
        }
        double[] sorted = frameRms.clone();
        Arrays.sort(sorted);
        double noiseFloor = sorted[(int) (sorted.length * 0.1)];
        double threshold = Math.max(0.012, noiseFloor * 3);

        int first = -1, last = -1, voicedFrames = 0;
        for (int f = 0; f < frames; f++) {
            if (frameRms[f] > threshold) {
                voicedFrames++;
                if (first < 0) first = f;
                last = f;
            }
        }
        double speechSeconds = voicedFrames * 0.02;

        short[] kept = samples;
        if (first >= 0 && speechSeconds >= 0.2) {
            int pad = (int) (0.25 * rate);
            int from = Math.max(0, first * frame - pad);
            int to = Math.min(samples.length, (last + 1) * frame + pad);
            kept = Arrays.copyOfRange(samples, from, to);
        }

        // Bring quiet recordings up to a healthy level for the recognizer.
        if (peak > 0.005) {
            double gain = Math.min(6.0, 0.85 / peak);
            if (gain > 1.2) {
                for (int i = 0; i < kept.length; i++) {
                    kept[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(kept[i] * gain)));
                }
            }
        }
        return new Recording(toWav(toBytes(kept), fmt), duration, speechSeconds, peak);
    }

    private static double rms(byte[] buffer, int length) {
        double sum = 0;
        int count = length / 2;
        for (int i = 0; i + 1 < length; i += 2) {
            double v = (short) ((buffer[i] & 0xff) | (buffer[i + 1] << 8)) / 32768.0;
            sum += v * v;
        }
        return count == 0 ? 0 : Math.sqrt(sum / count);
    }

    private static short[] toSamples(byte[] raw) {
        short[] samples = new short[raw.length / 2];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) ((raw[2 * i] & 0xff) | (raw[2 * i + 1] << 8));
        }
        return samples;
    }

    private static byte[] toBytes(short[] samples) {
        byte[] bytes = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            bytes[2 * i] = (byte) (samples[i] & 0xff);
            bytes[2 * i + 1] = (byte) ((samples[i] >> 8) & 0xff);
        }
        return bytes;
    }

    // ── Playback & WAV ────────────────────────────────────────────────

    /** Plays a WAV recording back through the speakers (non-blocking). */
    public static void play(byte[] wav) {
        if (wav == null || wav.length <= 44) return;
        Thread thread = new Thread(() -> {
            try (AudioInputStream stream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav))) {
                Clip clip = AudioSystem.getClip();
                clip.addLineListener(event -> {
                    if (event.getType() == LineEvent.Type.STOP) clip.close();
                });
                clip.open(stream);
                clip.start();
            } catch (Exception ex) {
                System.err.println("Không phát lại được bản ghi: " + ex.getMessage());
            }
        }, "playback");
        thread.setDaemon(true);
        thread.start();
    }

    private static byte[] toWav(byte[] rawData, AudioFormat format) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(rawData.length + 44)) {
            int byteRate = (int) (format.getSampleRate() * format.getFrameSize());
            writeString(out, "RIFF");
            writeInt(out, rawData.length + 36);
            writeString(out, "WAVE");
            writeString(out, "fmt ");
            writeInt(out, 16);
            writeShort(out, 1);
            writeShort(out, format.getChannels());
            writeInt(out, (int) format.getSampleRate());
            writeInt(out, byteRate);
            writeShort(out, format.getFrameSize());
            writeShort(out, format.getSampleSizeInBits());
            writeString(out, "data");
            writeInt(out, rawData.length);
            out.write(rawData);
            return out.toByteArray();
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeString(ByteArrayOutputStream out, String value) throws IOException {
        out.write(value.getBytes("ASCII"));
    }
}
