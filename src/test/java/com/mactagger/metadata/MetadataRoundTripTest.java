package com.mactagger.metadata;

import com.mactagger.model.TagData;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Epic("Metadata")
@Feature("Tag read / write")
@Tag("integration")
class MetadataRoundTripTest {

    private static final String FORMATS = "wav,mp3,flac";

    @TempDir
    Path dir;

    private final MetadataService service = new MetadataService();

    static Map<Field, String> fullTagSet() {
        Map<Field, String> v = new EnumMap<>(Field.class);
        v.put(Field.TITLE, "Título – テスト (Radio Edit)");
        v.put(Field.ARTIST, "Some Artist");
        v.put(Field.ALBUM, "Great Album");
        v.put(Field.ALBUM_ARTIST, "Various Artists");
        v.put(Field.YEAR, "2024");
        v.put(Field.GENRE, "Electronic");
        v.put(Field.TRACK, "3/12");
        v.put(Field.DISC, "1/2");
        v.put(Field.COMMENT, "hello comment");
        return v;
    }

    private static TagData noArtwork(Map<Field, String> values) {
        return new TagData(values, null, false);
    }

    @ParameterizedTest(name = "{0}: all 9 fields survive a write/read round trip")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Write and read every editable field")
    void everyFieldRoundTrips(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Map<Field, String> written = fullTagSet();

        Allure.step("Write all tags", () -> service.write(f, noArtwork(written)));
        TagData back = Allure.step("Read them back", () -> service.read(f).data());

        SoftAssertions soft = new SoftAssertions();
        for (Field field : Field.values()) {
            soft.assertThat(back.get(field)).as("%s / %s", ext, field.label()).isEqualTo(written.get(field));
        }
        soft.assertAll();
    }

    @ParameterizedTest(name = "{0}: an untagged file reads as empty fields")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Read untagged file")
    void untaggedFileHasEmptyFields(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "blank", ext);
        TagData data = service.read(f).data();
        for (Field field : Field.values()) {
            assertThat(data.get(field)).as(field.label()).isEmpty();
        }
        assertThat(data.artwork()).isNull();
    }

    @ParameterizedTest(name = "{0}: changing one field leaves the others alone")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Partial update")
    void partialUpdateKeepsOtherFields(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        service.write(f, noArtwork(fullTagSet()));

        Map<Field, String> edited = new EnumMap<>(service.read(f).data().values());
        edited.put(Field.YEAR, "2025");
        service.write(f, noArtwork(edited));

        TagData back = service.read(f).data();
        assertThat(back.get(Field.YEAR)).isEqualTo("2025");
        assertThat(back.get(Field.ARTIST)).isEqualTo("Some Artist");
        assertThat(back.get(Field.TITLE)).isEqualTo("Título – テスト (Radio Edit)");
        assertThat(back.get(Field.TRACK)).isEqualTo("3/12");
    }

    @ParameterizedTest(name = "{0}: emptying a field removes it from the file")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Clear a field")
    void clearingFieldsRemovesThem(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        service.write(f, noArtwork(fullTagSet()));

        Map<Field, String> edited = new EnumMap<>(fullTagSet());
        edited.put(Field.COMMENT, "");
        edited.put(Field.GENRE, "   ");
        edited.put(Field.DISC, "");
        service.write(f, noArtwork(edited));

        TagData back = service.read(f).data();
        assertThat(back.get(Field.COMMENT)).isEmpty();
        assertThat(back.get(Field.GENRE)).isEmpty();
        assertThat(back.get(Field.DISC)).isEmpty();
        assertThat(back.get(Field.TITLE)).isNotEmpty();
    }

    @ParameterizedTest(name = "{0}: writing twice gives an identical result")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Idempotent save")
    void savingTwiceIsIdempotent(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        service.write(f, noArtwork(fullTagSet()));
        TagData first = service.read(f).data();
        service.write(f, noArtwork(first.values()));
        assertThat(service.read(f).data().values()).isEqualTo(first.values());
    }

    @ParameterizedTest(name = "{0}: track/disc accept \"7\" and \"7/9\"")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Track and disc numbers")
    void trackNumberFormats(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Map<Field, String> v = new EnumMap<>(Field.class);
        v.put(Field.TRACK, "7");
        v.put(Field.DISC, "2/9");
        service.write(f, noArtwork(v));
        TagData back = service.read(f).data();
        assertThat(back.get(Field.TRACK)).isEqualTo("7");
        assertThat(back.get(Field.DISC)).isEqualTo("2/9");
    }

    @ParameterizedTest(name = "{0}: non-numeric track is rejected and the file is untouched")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Validation")
    void invalidNumbersAreRejected(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        long before = f.length();
        Map<Field, String> bad = new EnumMap<>(Field.class);
        bad.put(Field.TRACK, "abc");
        assertThatThrownBy(() -> service.write(f, noArtwork(bad))).hasMessageContaining("Track #");
        Map<Field, String> bad2 = new EnumMap<>(Field.class);
        bad2.put(Field.DISC, "1/x");
        assertThatThrownBy(() -> service.write(f, noArtwork(bad2))).hasMessageContaining("Disc #");
        assertThat(f.length()).as("file not modified").isEqualTo(before);
    }

    @Test
    @Story("Read-only files")
    void readOnlyFileIsReportedNotCorrupted() throws Exception {
        File f = AudioFixtures.create(dir, "locked", "mp3");
        Assumptions.assumeTrue(f.setWritable(false) && !f.canWrite(), "cannot make file read-only here (running as root?)");
        try {
            assertThatThrownBy(() -> service.write(f, noArtwork(fullTagSet())))
                    .isInstanceOf(IOException.class).hasMessageContaining("read-only");
        } finally {
            f.setWritable(true);
        }
    }

    @ParameterizedTest(name = "{0}: audio properties are reported")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Audio info")
    void audioInfoIsReported(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        var info = service.read(f).info();
        assertThat(info.sampleRate()).isEqualTo(44100);
        assertThat(info.summary()).isNotBlank().contains("44.1 kHz");
    }

    @Test
    @Story("Supported formats")
    void supportedExtensionsMatchTheSpec() {
        assertThat(MetadataService.SUPPORTED_EXTENSIONS).contains("mp3", "flac", "m4a", "ogg", "wav");
        assertThat(FORMATS.split(",")).hasSize(3);
    }
}
