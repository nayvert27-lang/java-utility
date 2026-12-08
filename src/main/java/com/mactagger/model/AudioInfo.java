package com.mactagger.model;

/**
 * Технические свойства аудиофайла только для чтения.
 */
public record AudioInfo(String format, String bitrate, int sampleRate, int lengthSeconds, String tagType) {

    public String summary() {
        StringBuilder sb = new StringBuilder();
        append(sb, format);
        if (bitrate != null && !bitrate.isBlank() && !"-1".equals(bitrate)) {
            append(sb, bitrate.replace("~", "") + " kbps");
        }
        if (sampleRate > 0) {
            append(sb, String.format("%.1f kHz", sampleRate / 1000.0).replace(".0 ", " "));
        }
        if (lengthSeconds > 0) {
            append(sb, String.format("%d:%02d", lengthSeconds / 60, lengthSeconds % 60));
        }
        append(sb, tagType);
        return sb.toString();
    }

    private static void append(StringBuilder sb, String s) {
        if (s == null || s.isBlank()) {
            return;
        }
        if (!sb.isEmpty()) {
            sb.append("  ·  ");
        }
        sb.append(s);
    }
}
