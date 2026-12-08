package com.mactagger.metadata;

import com.mactagger.model.Track.Field;
import com.mactagger.service.FilenameParser;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Metadata")
@Feature("Auto-fill from filename")
@Tag("unit")
class FilenameParserTest {

    private static Map<Field, String> smart(String name) {
        return FilenameParser.parse(name, FilenameParser.SMART);
    }

    @ParameterizedTest(name = "{0} → artist={1}, title={2}")
    @CsvSource(delimiter = '|', textBlock = """
            Daft Punk - One More Time (Radio Edit).mp3 | Daft Punk       | One More Time (Radio Edit)
            50 Cent - In Da Club.mp3                   | 50 Cent         | In Da Club
            Jay-Z - Encore.mp3                         | Jay-Z           | Encore
            Boards_of_Canada_-_Roygbiv.mp3             | Boards of Canada| Roygbiv
            Björk – Hyperballad.flac                   | Björk           | Hyperballad
            """)
    void artistTitleLayouts(String file, String artist, String title) {
        Map<Field, String> r = smart(file);
        assertThat(r).containsEntry(Field.ARTIST, artist.trim()).containsEntry(Field.TITLE, title.trim());
        assertThat(r).doesNotContainKey(Field.TRACK);
    }

    @Test
    void trackArtistTitle() {
        assertThat(smart("03 - Massive Attack - Teardrop.flac")).containsEntry(Field.TRACK, "3")
                .containsEntry(Field.ARTIST, "Massive Attack").containsEntry(Field.TITLE, "Teardrop");
    }

    @Test
    void trackAndTitleOnly() {
        assertThat(smart("07. Windowlicker.m4a")).containsEntry(Field.TRACK, "7")
                .containsEntry(Field.TITLE, "Windowlicker").doesNotContainKey(Field.ARTIST);
    }

    @Test
    void unparseableNameFallsBackToTitle() {
        assertThat(smart("Untitled demo.wav")).containsOnlyKeys(Field.TITLE).containsEntry(Field.TITLE, "Untitled demo");
    }

    @Test
    void customPatternWithAllPlaceholders() {
        Map<Field, String> r = FilenameParser.parse("Artist A - Some Album - 05 - Song Name.mp3",
                "%artist% - %album% - %track% - %title%");
        assertThat(r).containsEntry(Field.ARTIST, "Artist A").containsEntry(Field.ALBUM, "Some Album")
                .containsEntry(Field.TRACK, "5").containsEntry(Field.TITLE, "Song Name");
    }

    @Test
    void customPatternKeepsHyphensInsideNames() {
        assertThat(FilenameParser.parse("Jay-Z - Encore.mp3", "%artist% - %title%"))
                .containsEntry(Field.ARTIST, "Jay-Z").containsEntry(Field.TITLE, "Encore");
    }

    @Test
    void folderPatternReadsTheParentDirectory() {
        assertThat(FilenameParser.parse("Kid A/02 - Kid A.mp3", "%album%/%track% - %title%"))
                .containsEntry(Field.ALBUM, "Kid A").containsEntry(Field.TRACK, "2").containsEntry(Field.TITLE, "Kid A");
    }

    @Test
    void nonMatchingPatternGivesNothing() {
        assertThat(FilenameParser.parse("JustATitle.mp3", "%artist% - %title%")).isEmpty();
    }
}
