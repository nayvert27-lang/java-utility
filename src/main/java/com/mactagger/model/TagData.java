package com.mactagger.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Неизменяемый снимок значений тегов трека, используемый для передачи данных между потоком UI
 * и фоновым вводом-выводом.
 *
 * @param values         значения текстовых полей (никогда не null, пустая строка = отсутствует)
 * @param artwork        обложка или {@code null}, если её нет
 * @param artworkChanged нужно ли записывать обложку (заменить или удалить)
 */
public record TagData(Map<Track.Field, String> values, Artwork artwork, boolean artworkChanged) {

    public TagData {
        EnumMap<Track.Field, String> copy = new EnumMap<>(Track.Field.class);
        for (Track.Field f : Track.Field.values()) {
            String v = values.get(f);
            copy.put(f, v == null ? "" : v);
        }
        values = Collections.unmodifiableMap(copy);
    }

    public String get(Track.Field field) {
        return values.get(field);
    }
}
