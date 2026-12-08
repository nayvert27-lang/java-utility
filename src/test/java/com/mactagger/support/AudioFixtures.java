package com.mactagger.support;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Создаёт небольшие, но по-настоящему корректные аудиофайлы на чистой Java, чтобы тесты одинаково работали на macOS,
 * Linux и Windows без внешних кодировщиков.
 */
public final class AudioFixtures {

    private AudioFixtures() {
    }

    public static File create(Path dir, String baseName, String ext) throws IOException {
        File f = dir.resolve(baseName + "." + ext).toFile();
        switch (ext) {
            case "wav" -> Files.write(f.toPath(), wav());
            case "mp3" -> Files.write(f.toPath(), mp3());
            case "flac" -> Files.write(f.toPath(), flac());
            default -> throw new IllegalArgumentException("unsupported fixture type: " + ext);
        }
        return f;
    }

    /** 1 с, 44.1 кГц, 16 бит, моно PCM, синус 440 Гц. */
    public static byte[] wav() {
        int rate = 44100;
        int n = rate;
        ByteBuffer b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes()).putInt(n * 2);
        for (int i = 0; i < n; i++) {
            b.putShort((short) (Math.sin(2 * Math.PI * 440 * i / rate) * 8000));
        }
        return b.array();
    }

    /** 40 кадров MPEG-1 Layer III (128 кбит/с, 44.1 кГц, стерео) тишины ≈ 1 с. */
    public static byte[] mp3() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < 40; i++) {
            out.writeBytes(new byte[]{(byte) 0xFF, (byte) 0xFB, (byte) 0x90, (byte) 0x44});
            out.writeBytes(new byte[417 - 4]);
        }
        return out.toByteArray();
    }

    /** Минимальный корректный FLAC: STREAMINFO + один verbatim-кадр (4096 сэмплов, 44.1 кГц, 16 бит, моно). */
    public static byte[] flac() {
        int samples = 4096;

        // --- один кадр: заголовок, CRC-8, verbatim-субкадр, CRC-16
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        byte[] header = {(byte) 0xFF, (byte) 0xF8, (byte) 0xC9, 0x08, 0x00};
        frame.writeBytes(header);
        frame.write(crc8(header));
        frame.write(0x02); // заголовок субкадра: verbatim, без потерянных бит
        for (int i = 0; i < samples; i++) {
            int s = (int) (Math.sin(2 * Math.PI * 440 * i / 44100.0) * 8000);
            frame.write(s >> 8 & 0xFF);
            frame.write(s & 0xFF);
        }
        int crc16 = crc16(frame.toByteArray());
        frame.write(crc16 >> 8);
        frame.write(crc16 & 0xFF);
        int frameSize = frame.size();

        // --- STREAMINFO (34 байта)
        ByteBuffer si = ByteBuffer.allocate(34).order(ByteOrder.BIG_ENDIAN);
        si.putShort((short) samples).putShort((short) samples);
        si.put((byte) (frameSize >> 16)).put((byte) (frameSize >> 8)).put((byte) frameSize);
        si.put((byte) (frameSize >> 16)).put((byte) (frameSize >> 8)).put((byte) frameSize);
        long packed = (44100L << 44) | (0L << 41) | (15L << 36) | samples; // rate | channels-1 | bps-1 | total
        si.putLong(packed);
        si.put(new byte[16]); // MD5 неизвестен

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("fLaC".getBytes());
        out.write(0x80); // последний блок метаданных, тип STREAMINFO
        out.write(0);
        out.write(0);
        out.write(34);
        out.writeBytes(si.array());
        out.writeBytes(frame.toByteArray());
        return out.toByteArray();
    }

    private static int crc8(byte[] data) {
        int crc = 0;
        for (byte b : data) {
            crc ^= b & 0xFF;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x80) != 0 ? (crc << 1 ^ 0x07) & 0xFF : crc << 1 & 0xFF;
            }
        }
        return crc;
    }

    private static int crc16(byte[] data) {
        int crc = 0;
        for (byte b : data) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1 ^ 0x8005) & 0xFFFF : crc << 1 & 0xFFFF;
            }
        }
        return crc;
    }
}
