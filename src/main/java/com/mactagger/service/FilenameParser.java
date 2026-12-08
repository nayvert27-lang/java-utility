package com.mactagger.service;

import com.mactagger.model.Track;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Разбирает значения тегов из имён файлов.
 *
 * <p>Два режима:
 * <ul>
 *   <li>{@link #SMART} – перебирает список типичных схем, например {@code Artist - Title (Remix)},
 *       {@code 01 - Artist - Title}, {@code 01. Title}.</li>
 *   <li>Пользовательский шаблон с плейсхолдерами вроде {@code %track% - %artist% - %title%}.
 *       Поддерживаются: %artist% %title% %album% %albumartist% %year% %genre% %track% %disc% %comment% %skip%.</li>
 * </ul>
 */
public final class FilenameParser {

    public static final String SMART = "Smart (auto-detect)";

    public static final List<String> PRESETS = List.of(
            SMART,
            "%artist% - %title%",
            "%track% - %artist% - %title%",
            "%track%. %title%",
            "%track% - %title%",
            "%artist% - %album% - %track% - %title%",
            "%album%/%track% - %title%"
    );

    private static final List<Pattern> SMART_PATTERNS = List.of(
            // 01 - Artist - Title / 01. Artist - Title (явный разделитель, чтобы "50 Cent - X" оставался исполнителем)
            Pattern.compile("^(?<track>\\d{1,3})\\s*[-.)_]\\s*(?<artist>.+?)\\s+[-–—]\\s+(?<title>.+)$"),
            // Artist - Title (Remix)
            Pattern.compile("^(?<artist>.+?)\\s+[-–—]\\s+(?<title>.+)$"),
            // 01 - Title / 01. Title / 01 Title
            Pattern.compile("^(?<track>\\d{1,3})\\s*(?:[-.)_]\\s*|\\s+)(?<title>.+)$"),
            // Artist-Title (без пробелов вокруг дефиса)
            Pattern.compile("^(?<artist>[^-]+?)-(?<title>[^-]+)$")
    );

    private static final Map<String, Track.Field> PLACEHOLDERS = Map.of(
            "artist", Track.Field.ARTIST,
            "title", Track.Field.TITLE,
            "album", Track.Field.ALBUM,
            "albumartist", Track.Field.ALBUM_ARTIST,
            "year", Track.Field.YEAR,
            "genre", Track.Field.GENRE,
            "track", Track.Field.TRACK,
            "disc", Track.Field.DISC,
            "comment", Track.Field.COMMENT
    );

    private static final Pattern PLACEHOLDER = Pattern.compile("%([a-z]+)%");

    private FilenameParser() {
    }

    /**
     * @param relativePath имя файла (или "parent/filename", если шаблон содержит '/'), с расширением
     * @param pattern      {@link #SMART} или шаблон с плейсхолдерами
     * @return разобранные значения; пусто, если ничего не совпало
     */
    public static Map<Track.Field, String> parse(String relativePath, String pattern) {
        String name = stripExtension(relativePath);
        if (pattern == null || pattern.isBlank() || SMART.equals(pattern)) {
            name = name.substring(name.lastIndexOf('/') + 1);
            return parseSmart(normalize(name));
        }
        if (!pattern.contains("/")) {
            name = name.substring(name.lastIndexOf('/') + 1);
        }
        return parseWithPattern(normalize(name), pattern);
    }

    static Map<Track.Field, String> parseSmart(String name) {
        for (Pattern p : SMART_PATTERNS) {
            Matcher m = p.matcher(name);
            if (m.matches()) {
                return extract(m, List.of("track", "artist", "title"));
            }
        }
        Map<Track.Field, String> out = new EnumMap<>(Track.Field.class);
        if (!name.isBlank()) {
            out.put(Track.Field.TITLE, name.trim());
        }
        return out;
    }

    static Map<Track.Field, String> parseWithPattern(String name, String pattern) {
        StringBuilder regex = new StringBuilder("^");
        List<String> groups = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(pattern);
        int last = 0;
        int skip = 0;
        while (m.find()) {
            regex.append(literal(pattern.substring(last, m.start())));
            String key = m.group(1);
            if (PLACEHOLDERS.containsKey(key) && !groups.contains(key)) {
                groups.add(key);
                regex.append("(?<").append(key).append(">")
                        .append(key.equals("track") || key.equals("disc") ? "\\d+" : ".+?")
                        .append(")");
            } else {
                regex.append("(?<skip").append(skip++).append(">.*?)");
            }
            last = m.end();
        }
        regex.append(literal(pattern.substring(last))).append("$");
        Matcher nm = Pattern.compile(regex.toString()).matcher(name);
        if (!nm.matches()) {
            return new EnumMap<>(Track.Field.class);
        }
        return extract(nm, groups);
    }

    private static Map<Track.Field, String> extract(Matcher m, List<String> groups) {
        Map<Track.Field, String> out = new EnumMap<>(Track.Field.class);
        for (String g : groups) {
            String v;
            try {
                v = m.group(g);
            } catch (IllegalArgumentException e) {
                continue; // группы нет в этом регулярном выражении
            }
            if (v == null || v.isBlank()) {
                continue;
            }
            v = v.trim();
            Track.Field field = PLACEHOLDERS.get(g);
            if (field == Track.Field.TRACK || field == Track.Field.DISC) {
                v = v.replaceFirst("^0+(?=\\d)", "");
            }
            out.put(field, v);
        }
        return out;
    }

    /** Экранирует литеральный фрагмент; пробелы в шаблоне совпадают с одним или несколькими пробельными символами. */
    private static String literal(String s) {
        if (s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String part : s.split("(?<=\\s)|(?=\\s)")) {
            sb.append(part.isBlank() ? "\\s+" : Pattern.quote(part));
        }
        return sb.toString();
    }

    private static String normalize(String name) {
        String n = name;
        if (!n.contains(" ") && n.contains("_")) {
            n = n.replace('_', ' ');
        }
        return n.replaceAll("\\s+", " ").trim();
    }

    /** Имя файла без последнего расширения ("01 - Song.final.mp3" → "01 - Song.final"). */
    public static String titleFromFileName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static String stripExtension(String name) {
        int slash = name.lastIndexOf('/');
        int dot = name.lastIndexOf('.');
        return dot > slash ? name.substring(0, dot) : name;
    }
}
