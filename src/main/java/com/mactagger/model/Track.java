package com.mactagger.model;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.io.File;
import java.util.EnumMap;
import java.util.Map;

/**
 * Представление одного аудиофайла и его (возможно, несохранённых) метаданных в памяти.
 * Любые изменения свойств должны выполняться в потоке приложения JavaFX.
 */
public class Track {

    /** Текстовые поля, показываемые в редакторе, в порядке отображения. */
    public enum Field {
        TITLE("Title"),
        ARTIST("Artist"),
        ALBUM("Album"),
        ALBUM_ARTIST("Album Artist"),
        YEAR("Year"),
        GENRE("Genre"),
        TRACK("Track #"),
        DISC("Disc #"),
        COMMENT("Comment");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final File file;
    private final Map<Field, StringProperty> fields = new EnumMap<>(Field.class);
    private final ObjectProperty<Artwork> artwork = new SimpleObjectProperty<>(this, "artwork");
    private final BooleanProperty dirty = new SimpleBooleanProperty(this, "dirty", false);
    private boolean artworkChanged;
    /** Цветной оригинал обложки; {@link #artwork} показывает ч/б-производную, пока включён {@link #grayscale}. */
    private Artwork colorArtwork;
    private boolean grayscale;
    private AudioInfo audioInfo;

    public Track(File file) {
        this.file = file;
        for (Field f : Field.values()) {
            fields.put(f, new SimpleStringProperty(this, f.name(), ""));
        }
    }

    public File getFile() {
        return file;
    }

    public String getFileName() {
        return file.getName();
    }

    public StringProperty property(Field field) {
        return fields.get(field);
    }

    public String get(Field field) {
        return fields.get(field).get();
    }

    /** Задаёт поле из пользовательского ввода; помечает трек изменённым, если значение действительно изменилось. */
    public void edit(Field field, String value) {
        String v = value == null ? "" : value;
        if (!v.equals(get(field))) {
            fields.get(field).set(v);
            dirty.set(true);
        }
    }

    public ObjectProperty<Artwork> artworkProperty() {
        return artwork;
    }

    public Artwork getArtwork() {
        return artwork.get();
    }

    /** Заменяет (или удаляет при {@code null}) обложку как пользовательскую правку. */
    public void editArtwork(Artwork art) {
        colorArtwork = art;
        grayscale = false;
        artwork.set(art);
        artworkChanged = true;
        dirty.set(true);
    }

    /** Цветное изображение «под низом», даже пока показывается чёрно-белая версия. */
    public Artwork getColorArtwork() {
        return colorArtwork;
    }

    public boolean isGrayscale() {
        return grayscale;
    }

    /** Показывает {@code gray} (полученное из цветной обложки), запоминая цветной оригинал. */
    public void setGrayscale(Artwork gray) {
        grayscale = true;
        artwork.set(gray);
        artworkChanged = true;
        dirty.set(true);
    }

    /** Возвращает цветную обложку (включая обрезку, применённую за это время). */
    public void clearGrayscale() {
        if (!grayscale) {
            return;
        }
        grayscale = false;
        artwork.set(colorArtwork);
        artworkChanged = true;
        dirty.set(true);
    }

    public boolean isArtworkChanged() {
        return artworkChanged;
    }

    public BooleanProperty dirtyProperty() {
        return dirty;
    }

    public boolean isDirty() {
        return dirty.get();
    }

    public AudioInfo getAudioInfo() {
        return audioInfo;
    }

    /** Снимок текущего состояния редактора, безопасный для передачи в фоновый поток. */
    public TagData toTagData() {
        Map<Field, String> values = new EnumMap<>(Field.class);
        for (Field f : Field.values()) {
            values.put(f, get(f).trim());
        }
        return new TagData(values, getArtwork(), artworkChanged);
    }

    /** Загружает состояние, прочитанное с диска, отбрасывая несохранённые правки. */
    public void load(TagData data, AudioInfo info) {
        for (Field f : Field.values()) {
            fields.get(f).set(data.get(f));
        }
        artwork.set(data.artwork());
        colorArtwork = data.artwork();
        grayscale = false;
        audioInfo = info;
        markSaved();
    }

    public void markSaved() {
        artworkChanged = false;
        dirty.set(false);
    }
}
