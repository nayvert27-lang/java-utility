package com.mactagger.image;

import com.mactagger.model.Artwork;
import com.mactagger.model.TagData;
import com.mactagger.model.Track;
import com.mactagger.model.Track.Field;
import com.mactagger.service.ImageOps;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import com.mactagger.support.Images;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.EnumMap;

import static org.assertj.core.api.Assertions.assertThat;

/** Чёрно-белый фильтр должен быть обратимым слоем поверх цветной обложки. */
@Epic("Cover art")
@Feature("Non-destructive Black & White toggle")
@Tag("integration")
class GrayscaleToggleTest {

    @TempDir
    Path dir;

    private final MetadataService service = new MetadataService();
    private Track track;
    private Artwork colour;

    @BeforeEach
    void setUp() throws Exception {
        File f = AudioFixtures.create(dir, "song", "mp3");
        track = new Track(f);
        var r = service.read(f);
        track.load(r.data(), r.info());
        colour = Images.twoTone("png", 40, 40);
        track.editArtwork(colour);
    }

    private void toggleOn() throws Exception {
        track.setGrayscale(ImageOps.grayscale(track.getColorArtwork()));
    }

    @Test
    @Story("Toggle on then off")
    void switchingOffRestoresTheOriginalColours() throws Exception {
        Allure.step("Turn B&W on", this::toggleOn);
        assertThat(track.isGrayscale()).isTrue();
        assertThat(Images.isGray(Images.rgb(track.getArtwork(), 5, 5), 3)).isTrue();

        Allure.step("Turn B&W off", () -> track.clearGrayscale());
        assertThat(track.isGrayscale()).isFalse();
        assertThat(track.getArtwork()).isEqualTo(colour);
        assertThat(Images.rgb(track.getArtwork(), 5, 5)).isEqualTo(Images.RED);
        assertThat(Images.rgb(track.getArtwork(), 35, 5)).isEqualTo(Images.BLUE);
    }

    @Test
    @Story("Toggle repeatedly")
    void togglingManyTimesNeverDegradesTheOriginal() throws Exception {
        for (int i = 0; i < 5; i++) {
            toggleOn();
            track.clearGrayscale();
        }
        assertThat(track.getArtwork().data()).isEqualTo(colour.data());
        assertThat(track.getColorArtwork()).isSameAs(colour);
    }

    @Test
    @Story("Crop while B&W")
    void cropAppliedWhileGrayIsKeptWhenColourIsRestored() throws Exception {
        toggleOn();

        // как делает контроллер: обрезаем ЦВЕТНОЙ оригинал, затем заново получаем серую версию
        Artwork cropped = ImageOps.crop(track.getColorArtwork(), 0, 0, 20, 20);
        boolean wasGray = track.isGrayscale();
        track.editArtwork(cropped);
        if (wasGray) {
            track.setGrayscale(ImageOps.grayscale(cropped));
        }
        assertThat(Images.decode(track.getArtwork()).getWidth()).isEqualTo(20);
        assertThat(Images.isGray(Images.rgb(track.getArtwork(), 5, 5), 3)).as("still B&W after crop").isTrue();

        track.clearGrayscale();
        assertThat(Images.decode(track.getArtwork()).getWidth()).as("crop kept").isEqualTo(20);
        assertThat(Images.rgb(track.getArtwork(), 5, 5)).as("colour back").isEqualTo(Images.RED);
    }

    @Test
    @Story("New cover resets filter")
    void aNewCoverStartsInColour() throws Exception {
        toggleOn();
        track.editArtwork(Images.twoTone("jpg", 30, 30));
        assertThat(track.isGrayscale()).isFalse();
    }

    @Test
    @Story("Saved file")
    void theSavedFileContainsWhatIsShown() throws Exception {
        toggleOn();
        service.write(track.getFile(), track.toTagData());
        Artwork onDisk = service.read(track.getFile()).data().artwork();
        assertThat(Images.isGray(Images.rgb(onDisk, 5, 5), 3)).as("grey was written").isTrue();

        track.clearGrayscale();
        service.write(track.getFile(), track.toTagData());
        onDisk = service.read(track.getFile()).data().artwork();
        assertThat(Images.rgb(onDisk, 5, 5)).as("colour written back").isEqualTo(Images.RED);
    }

    @Test
    @Story("Revert")
    void revertDropsTheFilterAndLoadsTheDiskCover() throws Exception {
        service.write(track.getFile(), track.toTagData());       // цветная обложка сохранена
        toggleOn();
        var r = service.read(track.getFile());                    // Откат
        track.load(r.data(), r.info());
        assertThat(track.isGrayscale()).isFalse();
        assertThat(Images.rgb(track.getArtwork(), 5, 5)).isEqualTo(Images.RED);
    }

    @Test
    @Story("Dirty tracking")
    void togglingMarksTheTrackDirty() throws Exception {
        track.markSaved();
        toggleOn();
        assertThat(track.isDirty()).isTrue();
        assertThat(track.toTagData().artworkChanged()).isTrue();
        TagData data = new TagData(new EnumMap<>(Field.class), null, false);
        assertThat(data.artworkChanged()).isFalse();
    }
}
