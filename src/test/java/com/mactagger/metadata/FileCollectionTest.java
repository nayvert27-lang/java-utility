package com.mactagger.metadata;

import com.mactagger.service.MetadataService;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Import")
@Feature("Drag & drop / file discovery")
@Tag("integration")
class FileCollectionTest {

    @TempDir
    Path dir;

    private final MetadataService service = new MetadataService();

    private File touch(String rel) throws Exception {
        Path p = dir.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.write(p, new byte[]{1});
        return p.toFile();
    }

    @Test
    void foldersAreScannedRecursivelyAndUnsupportedFilesSkipped() throws Exception {
        File a = touch("album/01 a.mp3");
        File b = touch("album/disc2/02 b.FLAC");
        touch("album/cover.jpg");
        touch("album/notes.txt");
        touch("album/._01 a.mp3");   // «мусор» resource-fork от macOS
        File c = touch("loose.wav");

        List<File> found = service.collectAudioFiles(List.of(dir.resolve("album").toFile(), c));

        assertThat(found).containsExactlyInAnyOrder(a, b, c);
    }

    @Test
    void singleFilesAreAcceptedAndEmptyInputGivesEmptyList() throws Exception {
        File f = touch("x.ogg");
        assertThat(service.collectAudioFiles(List.of(f))).containsExactly(f);
        assertThat(service.collectAudioFiles(List.of())).isEmpty();
        assertThat(service.collectAudioFiles(List.of(touch("readme.md")))).isEmpty();
    }

    @Test
    void extensionMatchingIsCaseInsensitive() throws Exception {
        assertThat(MetadataService.isSupported(touch("UPPER.MP3"))).isTrue();
        assertThat(MetadataService.isSupported(touch("mixed.Wav"))).isTrue();
        assertThat(MetadataService.isSupported(touch("noext"))).isFalse();
    }
}
