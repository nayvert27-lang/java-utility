package com.mactagger.metadata;

import com.mactagger.model.TagData;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Для фикстур M4A нужен {@code afconvert} от Apple, поэтому тест работает только на macOS. */
@Epic("Metadata")
@Feature("MP4 / M4A")
@Tag("integration")
@EnabledOnOs(OS.MAC)
class Mp4RoundTripTest {

    @TempDir
    Path dir;

    @Test
    void m4aTagsRoundTrip() throws Exception {
        File wav = AudioFixtures.create(dir, "src", "wav");
        File m4a = dir.resolve("song.m4a").toFile();
        Process p = new ProcessBuilder("afconvert", "-f", "m4af", "-d", "aac", wav.getPath(), m4a.getPath())
                .redirectErrorStream(true).start();
        Assumptions.assumeTrue(p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0 && Files.size(m4a.toPath()) > 0);

        var values = MetadataRoundTripTest.fullTagSet();
        MetadataService service = new MetadataService();
        service.write(m4a, new TagData(values, null, false));
        TagData back = service.read(m4a).data();
        for (Field f : Field.values()) {
            assertThat(back.get(f)).as(f.label()).isEqualTo(values.get(f));
        }
    }
}
