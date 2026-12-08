package com.mactagger.metadata;

import com.mactagger.model.Track;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import com.mactagger.support.Images;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет тот же сценарий загрузка → правка → «Сохранить все» / «Откатить», что и UI, на настоящих файлах
 * трёх форматов, с боевой моделью {@link Track} и {@link MetadataService}.
 */
@Epic("Metadata")
@Feature("Batch editing, Save All and Revert")
@Tag("integration")
class BatchWorkflowTest {

    @TempDir
    Path dir;

    private final MetadataService service = new MetadataService();
    private final List<Track> tracks = new ArrayList<>();

    /** 5 файлов: 2 mp3, 2 wav, 1 flac, у каждого свои title и artist. */
    @BeforeEach
    void createLibrary() throws Exception {
        String[] exts = {"mp3", "mp3", "wav", "wav", "flac"};
        for (int i = 0; i < exts.length; i++) {
            File f = AudioFixtures.create(dir, "track" + (i + 1), exts[i]);
            Map<Field, String> v = new java.util.EnumMap<>(Field.class);
            v.put(Field.TITLE, "Title " + (i + 1));
            v.put(Field.ARTIST, "Artist " + (i + 1));
            v.put(Field.ALBUM, "Old Album");
            service.write(f, new com.mactagger.model.TagData(v, null, false));
            tracks.add(load(f));
        }
    }

    private Track load(File f) throws Exception {
        Track t = new Track(f);
        var r = service.read(f);
        t.load(r.data(), r.info());
        return t;
    }

    /** Что делает «Сохранить все»: записывает каждый изменённый трек и сбрасывает его флаг. */
    private void saveAll() throws Exception {
        for (Track t : tracks) {
            if (t.isDirty()) {
                service.write(t.getFile(), t.toTagData());
                t.markSaved();
            }
        }
    }

    @Test
    @Story("Batch edit")
    void yearTypedOnFiveTracksIsAppliedToAllFive() throws Exception {
        Allure.step("Change Year on all 5 selected tracks", () -> tracks.forEach(t -> t.edit(Field.YEAR, "2024")));
        assertThat(tracks).allMatch(Track::isDirty);

        Allure.step("Save All", this::saveAll);
        assertThat(tracks).noneMatch(Track::isDirty);

        for (Track t : tracks) {
            var onDisk = service.read(t.getFile()).data();
            assertThat(onDisk.get(Field.YEAR)).as(t.getFileName()).isEqualTo("2024");
            assertThat(onDisk.get(Field.ALBUM)).as("untouched field").isEqualTo("Old Album");
        }
        assertThat(service.read(tracks.get(0).getFile()).data().get(Field.TITLE)).isEqualTo("Title 1");
        assertThat(service.read(tracks.get(4).getFile()).data().get(Field.TITLE)).isEqualTo("Title 5");
    }

    @Test
    @Story("Batch edit")
    void batchEditingAlbumKeepsEachTracksOwnTitle() throws Exception {
        tracks.forEach(t -> t.edit(Field.ALBUM, "New Album"));
        saveAll();
        Map<String, String> titles = new LinkedHashMap<>();
        for (Track t : tracks) {
            var d = service.read(t.getFile()).data();
            assertThat(d.get(Field.ALBUM)).isEqualTo("New Album");
            titles.put(t.getFileName(), d.get(Field.TITLE));
        }
        assertThat(titles.values()).containsExactly("Title 1", "Title 2", "Title 3", "Title 4", "Title 5");
    }

    @Test
    @Story("Save All")
    void saveAllOnlyWritesFilesThatChanged() throws Exception {
        long old = System.currentTimeMillis() - 3_600_000L;
        tracks.forEach(t -> assertThat(t.getFile().setLastModified(old)).isTrue());

        tracks.get(2).edit(Field.GENRE, "Ambient");
        saveAll();

        for (int i = 0; i < tracks.size(); i++) {
            long modified = tracks.get(i).getFile().lastModified();
            if (i == 2) {
                assertThat(modified).as("changed file rewritten").isGreaterThan(old + 1000);
            } else {
                assertThat(modified).as("untouched file " + i).isBetween(old - 2000, old + 2000); // точность временной метки ФС различается
            }
        }
    }

    @Test
    @Story("Dirty tracking")
    void typingTheSameValueDoesNotMarkTrackDirty() {
        Track t = tracks.get(0);
        t.edit(Field.TITLE, "Title 1");
        t.edit(Field.ARTIST, "Artist 1");
        assertThat(t.isDirty()).isFalse();
        t.edit(Field.TITLE, "Changed");
        assertThat(t.isDirty()).isTrue();
    }

    @Test
    @Story("Revert")
    void revertDiscardsUnsavedEditsIncludingCoverArt() throws Exception {
        Track t = tracks.get(0);
        t.edit(Field.TITLE, "Oops");
        t.edit(Field.YEAR, "1999");
        t.editArtwork(Images.twoTone("jpg", 32, 32));
        assertThat(t.isDirty()).isTrue();

        var r = service.read(t.getFile());   // что делает «Откат»
        t.load(r.data(), r.info());

        assertThat(t.isDirty()).isFalse();
        assertThat(t.get(Field.TITLE)).isEqualTo("Title 1");
        assertThat(t.get(Field.YEAR)).isEmpty();
        assertThat(t.getArtwork()).isNull();
        assertThat(t.isArtworkChanged()).isFalse();
    }

    @Test
    @Story("Revert")
    void revertAfterSaveShowsTheSavedValuesNotTheOriginals() throws Exception {
        Track t = tracks.get(1);
        t.edit(Field.TITLE, "Saved title");
        saveAll();
        t.edit(Field.TITLE, "Unsaved title");

        var r = service.read(t.getFile());
        t.load(r.data(), r.info());

        assertThat(t.get(Field.TITLE)).isEqualTo("Saved title");
    }

    @Test
    @Story("Save All")
    void oneFailingFileDoesNotStopTheOthers() throws Exception {
        File locked = tracks.get(1).getFile();
        Assumptions.assumeTrue(locked.setWritable(false) && !locked.canWrite(), "cannot make read-only here");
        try {
            tracks.forEach(t -> t.edit(Field.YEAR, "2030"));
            List<String> failed = new ArrayList<>();
            for (Track t : tracks) {
                try {
                    service.write(t.getFile(), t.toTagData());
                    t.markSaved();
                } catch (Exception e) {
                    failed.add(t.getFileName());
                }
            }
            assertThat(failed).containsExactly("track2.mp3");
            assertThat(tracks.get(1).isDirty()).as("failed track stays dirty").isTrue();
            assertThat(service.read(tracks.get(0).getFile()).data().get(Field.YEAR)).isEqualTo("2030");
            assertThat(service.read(tracks.get(4).getFile()).data().get(Field.YEAR)).isEqualTo("2030");
        } finally {
            locked.setWritable(true);
        }
    }
}
