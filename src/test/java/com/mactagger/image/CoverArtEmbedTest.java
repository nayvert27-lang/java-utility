package com.mactagger.image;

import com.mactagger.model.Artwork;
import com.mactagger.model.TagData;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import com.mactagger.support.Images;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Cover art")
@Feature("Embed / export / remove")
@Tag("integration")
class CoverArtEmbedTest {

    @TempDir
    Path dir;

    private final MetadataService service = new MetadataService();

    private static TagData withCover(Artwork a) {
        return new TagData(new EnumMap<>(Field.class), a, true);
    }

    @ParameterizedTest(name = "{0}: JPEG cover is embedded byte-for-byte")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Embed cover")
    void jpegCoverIsEmbeddedAndReadBack(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Artwork jpeg = Images.twoTone("jpg", 120, 80);

        Allure.step("Embed", () -> service.write(f, withCover(jpeg)));
        Artwork back = service.read(f).data().artwork();

        assertThat(back).isNotNull();
        assertThat(back.data()).isEqualTo(jpeg.data());
        assertThat(back.mimeType()).isEqualTo("image/jpeg");
        assertThat(Images.decode(back).getWidth()).isEqualTo(120);
        assertThat(Images.decode(back).getHeight()).isEqualTo(80);
    }

    @ParameterizedTest(name = "{0}: PNG cover keeps its type")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Embed cover")
    void pngCoverKeepsMimeType(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Artwork png = Images.twoTone("png", 64, 64);
        service.write(f, withCover(png));
        Artwork back = service.read(f).data().artwork();
        assertThat(back.mimeType()).isEqualTo("image/png");
        assertThat(back.data()).isEqualTo(png.data());
    }

    @ParameterizedTest(name = "{0}: exported cover is a valid image of the original size")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Export cover")
    void exportedCoverIsIdenticalToTheEmbeddedOne(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Artwork jpeg = Images.twoTone("jpg", 90, 90);
        service.write(f, withCover(jpeg));

        File exported = dir.resolve("cover.jpg").toFile();
        Files.write(exported.toPath(), service.read(f).data().artwork().data()); // что делает «Export…»

        assertThat(exported).exists().hasSize(jpeg.size());
        assertThat(javax.imageio.ImageIO.read(exported).getWidth()).isEqualTo(90);
    }

    @ParameterizedTest(name = "{0}: replacing a cover leaves exactly one")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Replace cover")
    void replacingCoverDoesNotKeepTheOldOne(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        service.write(f, withCover(Images.twoTone("jpg", 50, 50)));
        Artwork second = Images.twoTone("jpg", 70, 40);
        service.write(f, withCover(second));

        Artwork back = service.read(f).data().artwork();
        assertThat(back.data()).isEqualTo(second.data());
    }

    @ParameterizedTest(name = "{0}: removing the cover clears it")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Remove cover")
    void removingCoverClearsIt(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        service.write(f, withCover(Images.twoTone("jpg", 50, 50)));
        service.write(f, withCover(null));
        assertThat(service.read(f).data().artwork()).isNull();
    }

    @ParameterizedTest(name = "{0}: a text-only save keeps the existing cover")
    @ValueSource(strings = {"wav", "mp3", "flac"})
    @Story("Cover survives text edits")
    void textOnlySaveKeepsCover(String ext) throws Exception {
        File f = AudioFixtures.create(dir, "song", ext);
        Artwork cover = Images.twoTone("jpg", 50, 50);
        service.write(f, withCover(cover));

        Map<Field, String> v = new EnumMap<>(Field.class);
        v.put(Field.TITLE, "New title");
        service.write(f, new TagData(v, null, false)); // artworkChanged = false

        TagData back = service.read(f).data();
        assertThat(back.get(Field.TITLE)).isEqualTo("New title");
        assertThat(back.artwork()).isNotNull();
        assertThat(back.artwork().data()).isEqualTo(cover.data());
    }
}
