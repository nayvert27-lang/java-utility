package com.mactagger.service;

import com.mactagger.model.Artwork;
import com.mactagger.model.AudioInfo;
import com.mactagger.model.TagData;
import com.mactagger.model.Track;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.audio.AudioHeader;
import org.jaudiotagger.audio.mp3.MP3File;
import org.jaudiotagger.audio.wav.WavOptions;
import org.jaudiotagger.audio.wav.WavSaveOptions;
import org.jaudiotagger.tag.FieldDataInvalidException;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.TagOptionSingleton;
import org.jaudiotagger.tag.id3.ID3v11Tag;
import org.jaudiotagger.tag.images.ArtworkFactory;
import org.jaudiotagger.tag.reference.ID3V2Version;
import org.jaudiotagger.tag.reference.PictureTypes;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Тонкая обёртка над JAudiotagger. Все методы выполняют блокирующий файловый ввод-вывод и должны
 * вызываться из фонового потока.
 */
public class MetadataService {

    public static final Set<String> SUPPORTED_EXTENSIONS =
            Set.of("mp3", "flac", "m4a", "m4b", "ogg", "wav", "aif", "aiff");

    /** Сильная ссылка, чтобы настройка логгера не была удалена сборщиком мусора. */
    private static final Logger JAT_LOGGER = Logger.getLogger("org.jaudiotagger");

    static {
        JAT_LOGGER.setLevel(Level.OFF);
        TagOptionSingleton opts = TagOptionSingleton.getInstance();
        // ID3v2.3 — то, что Finder, Music.app и большинство плееров читают надёжнее всего.
        opts.setID3V2Version(ID3V2Version.ID3_V23);
        opts.setWavOptions(WavOptions.READ_ID3_UNLESS_ONLY_INFO);
        opts.setWavSaveOptions(WavSaveOptions.SAVE_BOTH);
        opts.setPadNumbers(false);
    }

    public static boolean isSupported(File f) {
        return f.isFile() && !f.getName().startsWith("._") && SUPPORTED_EXTENSIONS.contains(extension(f));
    }

    public static String extension(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** Раскрывает перетащенные файлы и папки (рекурсивно) в отсортированный список поддерживаемых аудиофайлов. */
    public List<File> collectAudioFiles(List<File> roots) throws IOException {
        List<File> out = new ArrayList<>();
        for (File root : roots) {
            if (root.isDirectory()) {
                try (Stream<Path> walk = Files.walk(root.toPath())) {
                    walk.map(Path::toFile).filter(MetadataService::isSupported).sorted().forEach(out::add);
                }
            } else if (isSupported(root)) {
                out.add(root);
            }
        }
        return out;
    }

    public record ReadResult(TagData data, AudioInfo info) {
    }

    public ReadResult read(File file) throws Exception {
        AudioFile af = AudioFileIO.read(file);
        Tag tag = af.getTag();
        Map<Track.Field, String> values = new EnumMap<>(Track.Field.class);
        Artwork artwork = null;
        String tagType = "No tag";
        if (tag != null) {
            values.put(Track.Field.TITLE, first(tag, FieldKey.TITLE));
            values.put(Track.Field.ARTIST, first(tag, FieldKey.ARTIST));
            values.put(Track.Field.ALBUM, first(tag, FieldKey.ALBUM));
            values.put(Track.Field.ALBUM_ARTIST, first(tag, FieldKey.ALBUM_ARTIST));
            values.put(Track.Field.YEAR, first(tag, FieldKey.YEAR));
            values.put(Track.Field.GENRE, first(tag, FieldKey.GENRE));
            values.put(Track.Field.TRACK, numberPair(first(tag, FieldKey.TRACK), first(tag, FieldKey.TRACK_TOTAL)));
            values.put(Track.Field.DISC, numberPair(first(tag, FieldKey.DISC_NO), first(tag, FieldKey.DISC_TOTAL)));
            values.put(Track.Field.COMMENT, first(tag, FieldKey.COMMENT));
            org.jaudiotagger.tag.images.Artwork art = tag.getFirstArtwork();
            if (art != null && art.getBinaryData() != null && art.getBinaryData().length > 0) {
                artwork = new Artwork(art.getBinaryData(), art.getMimeType());
            }
            tagType = describeTag(af, tag);
        }
        AudioHeader h = af.getAudioHeader();
        AudioInfo info = h == null
                ? new AudioInfo(extension(file).toUpperCase(Locale.ROOT), null, 0, 0, tagType)
                : new AudioInfo(h.getFormat(), h.getBitRate(), h.getSampleRateAsNumber(), h.getTrackLength(), tagType);
        return new ReadResult(new TagData(values, artwork, false), info);
    }

    /** Записывает в файл все текстовые поля (и обложку, если она изменилась). */
    public void write(File file, TagData data) throws Exception {
        if (!file.canWrite()) {
            throw new IOException("File is read-only: " + file.getName());
        }
        AudioFile af = AudioFileIO.read(file);
        Tag tag = af.getTagOrCreateAndSetDefault();

        set(tag, FieldKey.TITLE, data.get(Track.Field.TITLE));
        set(tag, FieldKey.ARTIST, data.get(Track.Field.ARTIST));
        set(tag, FieldKey.ALBUM, data.get(Track.Field.ALBUM));
        set(tag, FieldKey.ALBUM_ARTIST, data.get(Track.Field.ALBUM_ARTIST));
        set(tag, FieldKey.YEAR, data.get(Track.Field.YEAR));
        set(tag, FieldKey.GENRE, data.get(Track.Field.GENRE));
        set(tag, FieldKey.COMMENT, data.get(Track.Field.COMMENT));
        setNumberPair(tag, FieldKey.TRACK, FieldKey.TRACK_TOTAL, data.get(Track.Field.TRACK), "Track #");
        setNumberPair(tag, FieldKey.DISC_NO, FieldKey.DISC_TOTAL, data.get(Track.Field.DISC), "Disc #");

        if (data.artworkChanged()) {
            tag.deleteArtworkField();
            Artwork art = data.artwork();
            if (art != null) {
                org.jaudiotagger.tag.images.Artwork jat = ArtworkFactory.getNew();
                jat.setBinaryData(art.data());
                jat.setMimeType(art.mimeType());
                jat.setPictureType(PictureTypes.DEFAULT_ID); // лицевая обложка
                jat.setDescription("");
                try {
                    jat.setImageFromData(); // заполняет ширину и высоту (нужно для изображений FLAC/Vorbis)
                } catch (Exception ignored) {
                    // для ID3/MP4 размеры необязательны
                }
                tag.setField(jat);
            }
        }

        // Держим устаревший тег ID3v1 (если он есть в файле) синхронизированным с тегом ID3v2.
        if (af instanceof MP3File mp3 && mp3.hasID3v1Tag() && mp3.hasID3v2Tag()) {
            try {
                mp3.setID3v1Tag(new ID3v11Tag(mp3.getID3v2Tag()));
            } catch (Exception ignored) {
                // не критично
            }
        }
        AudioFileIO.write(af);
    }

    // ---------------------------------------------------------------- помощники

    private static String first(Tag tag, FieldKey key) {
        try {
            String v = tag.getFirst(key);
            return v == null ? "" : v.trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String numberPair(String num, String total) {
        num = stripZero(num);
        total = stripZero(total);
        if (num.isEmpty()) {
            return total.isEmpty() ? "" : "/" + total;
        }
        return total.isEmpty() ? num : num + "/" + total;
    }

    private static String stripZero(String s) {
        return s == null || s.isBlank() || s.trim().matches("0+") ? "" : s.trim();
    }

    private static void set(Tag tag, FieldKey key, String value) throws FieldDataInvalidException {
        try {
            if (value == null || value.isBlank()) {
                tag.deleteField(key);
            } else {
                tag.setField(key, value.trim());
            }
        } catch (UnsupportedOperationException e) {
            // Поле не поддерживается этим форматом тегов: молча пропускаем.
        }
    }

    private static void setNumberPair(Tag tag, FieldKey numKey, FieldKey totalKey, String value, String label)
            throws FieldDataInvalidException {
        String v = value == null ? "" : value.trim();
        String num = v;
        String total = "";
        int slash = v.indexOf('/');
        if (slash >= 0) {
            num = v.substring(0, slash).trim();
            total = v.substring(slash + 1).trim();
        }
        if (!num.matches("\\d*") || !total.matches("\\d*")) {
            throw new FieldDataInvalidException(label + " must be a number like 3 or 3/12, got \"" + v + "\"");
        }
        // Сначала удаляем оба: в MP4/ID3 номер и общее число делят один фрейм.
        try {
            tag.deleteField(numKey);
            tag.deleteField(totalKey);
        } catch (Exception ignored) {
            // игнорируем
        }
        try {
            if (!num.isEmpty()) {
                tag.setField(numKey, String.valueOf(Integer.parseInt(num)));
            }
            if (!total.isEmpty()) {
                tag.setField(totalKey, String.valueOf(Integer.parseInt(total)));
            }
        } catch (UnsupportedOperationException ignored) {
            // например, фрагмент INFO в WAV без итогов
        } catch (NumberFormatException e) {
            throw new FieldDataInvalidException(label + " is out of range: \"" + v + "\"");
        }
    }

    private static String describeTag(AudioFile af, Tag tag) {
        if (af instanceof MP3File mp3 && mp3.hasID3v2Tag()) {
            String cls = mp3.getID3v2Tag().getClass().getSimpleName(); // ID3v23Tag, ID3v24Tag ...
            return cls.replace("Tag", "").replace("ID3v2", "ID3v2.");
        }
        String n = tag.getClass().getSimpleName();
        return switch (n) {
            case "FlacTag", "VorbisCommentTag" -> "Vorbis comment";
            case "Mp4Tag" -> "MP4 tag";
            case "WavTag" -> "WAV (ID3 + INFO)";
            default -> n.replace("Tag", " tag");
        };
    }
}
