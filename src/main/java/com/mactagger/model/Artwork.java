package com.mactagger.model;

import java.util.Arrays;

/**
 * Байты встроенной обложки плюс MIME-тип. Считается неизменяемой.
 */
public final class Artwork {

    private final byte[] data;
    private final String mimeType;

    public Artwork(byte[] data, String mimeType) {
        this.data = data;
        this.mimeType = mimeType != null && !mimeType.isBlank() ? mimeType : sniffMimeType(data);
    }

    public static Artwork of(byte[] data) {
        return new Artwork(data, sniffMimeType(data));
    }

    public byte[] data() {
        return data;
    }

    public String mimeType() {
        return mimeType;
    }

    public int size() {
        return data.length;
    }

    public static String sniffMimeType(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (d.length >= 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            return "image/png";
        }
        if (d.length >= 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F') {
            return "image/gif";
        }
        return "image/jpeg";
    }

    /** Короткое название формата для отображения, например "JPEG". */
    public String formatName() {
        return switch (mimeType) {
            case "image/png" -> "PNG";
            case "image/gif" -> "GIF";
            default -> "JPEG";
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Artwork a && Arrays.equals(data, a.data);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(data);
    }
}
