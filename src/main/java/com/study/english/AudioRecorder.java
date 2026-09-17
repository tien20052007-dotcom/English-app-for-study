package com.study.english;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class AudioRecorder {
    private TargetDataLine targetLine;
    private ByteArrayOutputStream recordedOutput;
    private volatile boolean recording;

    public void startRecording() throws LineUnavailableException {
        AudioFormat format = getFormat();
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
        targetLine = (TargetDataLine) AudioSystem.getLine(info);
        targetLine.open(format);
        targetLine.start();
        recordedOutput = new ByteArrayOutputStream();
        recording = true;

        Thread captureThread = new Thread(() -> {
            byte[] buffer = new byte[4096];
            while (recording) {
                int bytesRead = targetLine.read(buffer, 0, buffer.length);
                if (bytesRead > 0) {
                    recordedOutput.write(buffer, 0, bytesRead);
                }
            }
            targetLine.stop();
            targetLine.close();
        }, "AudioCaptureThread");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    public byte[] stopRecording() throws IOException {
        recording = false;
        if (recordedOutput == null) {
            return new byte[0];
        }
        byte[] rawPcm = recordedOutput.toByteArray();
        return convertToWav(rawPcm, getFormat());
    }

    private AudioFormat getFormat() {
        return new AudioFormat(16000f, 16, 1, true, false);
    }

    private byte[] convertToWav(byte[] rawData, AudioFormat format) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writeWavHeader(out, rawData.length, format);
            out.write(rawData);
            return out.toByteArray();
        }
    }

    private void writeWavHeader(ByteArrayOutputStream out, int rawDataLength, AudioFormat format) throws IOException {
        int totalDataLen = rawDataLength + 36;
        int byteRate = (int) (format.getSampleRate() * format.getFrameSize());
        writeString(out, "RIFF");
        writeInt(out, totalDataLen);
        writeString(out, "WAVE");
        writeString(out, "fmt ");
        writeInt(out, 16);
        writeShort(out, (short) 1);
        writeShort(out, (short) format.getChannels());
        writeInt(out, (int) format.getSampleRate());
        writeInt(out, byteRate);
        writeShort(out, (short) format.getFrameSize());
        writeShort(out, (short) format.getSampleSizeInBits());
        writeString(out, "data");
        writeInt(out, rawDataLength);
    }

    private void writeInt(ByteArrayOutputStream out, int value) throws IOException {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    private void writeShort(ByteArrayOutputStream out, short value) throws IOException {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private void writeString(ByteArrayOutputStream out, String value) throws IOException {
        out.write(value.getBytes("ASCII"));
    }
}
