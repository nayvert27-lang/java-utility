package com.mactagger.ui;

import com.mactagger.model.Artwork;
import com.mactagger.model.TagData;
import com.mactagger.model.Track;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import com.mactagger.support.Images;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.File;
import java.util.EnumMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("UI")
@Feature("Cover art tools")
class CoverToolsUiTest extends UiTestBase {

    private Track track;
    private Artwork originalCover;

    @BeforeEach
    void loadTrackWithCover() throws Exception {
        File f = AudioFixtures.create(dir, "covered", "mp3");
        originalCover = Images.twoTone("png", 100, 60);     // красный | синий, альбомная ориентация
        new MetadataService().write(f, new TagData(new EnumMap<>(Field.class), originalCover, true));
        load(List.of(f));
        select(0);
        track = table().getSelectionModel().getSelectedItem();
    }

    private Button dialogButton(String text) {
        return lookup(".crop-dialog .button").match(n -> n instanceof Button b && text.equals(b.getText())).queryButton();
    }

    private DialogPane openCropDialog() {
        clickOn(button("#cropButton"));
        WaitForAsyncUtils.waitForFxEvents();
        DialogPane pane = lookup(".crop-dialog").query();
        assertThat(pane).as("crop dialog opened").isNotNull();
        return pane;
    }

    private Region root() {
        return (Region) stage.getScene().getRoot();
    }

    // ------------------------------------------------------------------ переключатель ч/б

    @Test
    @Story("Cover shown")
    void coverIsDisplayedAndToolsAreEnabled() {
        assertThat(find("#coverArt").isVisible()).isTrue();
        assertThat(button("#cropButton").isDisable()).isFalse();
        assertThat(button("#grayButton").isDisable()).isFalse();
        assertThat(button("#grayButton").getText()).isEqualTo("Black & White");
        assertThat(label("#coverInfoLabel").getText()).contains("100 × 60");
    }

    @Test
    @Story("Non-destructive B&W")
    void blackAndWhiteCanBeSwitchedOffAgainToRestoreTheColours() {
        Allure.step("Switch B&W on", () -> clickOn(button("#grayButton")));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.isGrayscale()).isTrue();
        assertThat(Images.isGray(Images.rgb(track.getArtwork(), 10, 10), 3)).isTrue();
        assertThat(button("#grayButton").getText()).isEqualTo("Restore Colour");
        assertThat(button("#grayButton").getStyleClass()).contains("active");
        assertThat(button("#saveButton").isDisable()).isFalse();

        Allure.step("Switch B&W off", () -> clickOn(button("#grayButton")));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.isGrayscale()).isFalse();
        assertThat(Images.rgb(track.getArtwork(), 10, 10)).isEqualTo(Images.RED);
        assertThat(Images.rgb(track.getArtwork(), 90, 10)).isEqualTo(Images.BLUE);
        assertThat(button("#grayButton").getText()).isEqualTo("Black & White");
        assertThat(button("#grayButton").getStyleClass()).doesNotContain("active");
    }

    @Test
    @Story("Non-destructive B&W")
    void toggleSurvivesSavingAndColourCanStillBeRestoredAfterwards() throws Exception {
        clickOn(button("#grayButton"));
        clickOn(button("#saveButton"));
        waitUntil(() -> !track.isDirty());
        assertThat(Images.isGray(Images.rgb(new MetadataService().read(track.getFile()).data().artwork(), 10, 10), 3))
                .as("grey cover written to the file").isTrue();

        // после сохранения цветной оригинал по-прежнему хранится в памяти на время сессии
        clickOn(button("#grayButton"));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(Images.rgb(track.getArtwork(), 10, 10)).isEqualTo(Images.RED);
    }

    @Test
    @Story("Remove cover")
    void removeCoverClearsItAndDisablesTheTools() {
        clickOn(button("#removeCoverButton"));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.getArtwork()).isNull();
        assertThat(find("#coverArt").isVisible()).isFalse();
        assertThat(find("#coverPlaceholder").isVisible()).isTrue();
        assertThat(button("#cropButton").isDisable()).isTrue();
        assertThat(button("#grayButton").isDisable()).isTrue();
    }

    // ------------------------------------------------------------------ обрезка

    @Test
    @Story("Crop")
    void cropDialogOpensWithASquareSelectionAndAppliesIt() {
        openCropDialog();
        clickOn(dialogButton("Apply"));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(lookup(".crop-dialog").tryQuery()).as("dialog closed").isEmpty();
        var img = Images.decode(track.getArtwork());
        assertThat(img.getWidth()).isEqualTo(60);       // 1:1 от изображения 100×60
        assertThat(img.getHeight()).isEqualTo(60);
        assertThat(label("#coverInfoLabel").getText()).contains("60 × 60");
    }

    @Test
    @Story("Crop")
    void cancellingTheCropLeavesTheCoverUntouched() {
        openCropDialog();
        clickOn(dialogButton("Cancel"));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.getArtwork()).isEqualTo(originalCover);
    }

    @Test
    @Story("Crop + B&W")
    void cropWhileBlackAndWhiteThenRestoreColourKeepsTheCrop() {
        clickOn(button("#grayButton"));
        openCropDialog();
        clickOn(dialogButton("Apply"));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(track.isGrayscale()).as("still B&W after crop").isTrue();
        assertThat(Images.decode(track.getArtwork()).getWidth()).isEqualTo(60);

        clickOn(button("#grayButton"));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.isGrayscale()).isFalse();
        assertThat(Images.decode(track.getArtwork()).getWidth()).as("crop kept").isEqualTo(60);
        assertThat(Images.isGray(Images.rgb(track.getArtwork(), 5, 30), 3)).as("colour is back").isFalse();
    }

    // ------------------------------------------------------------------ тема при редактировании

    @Test
    @Story("Theme switching during cover editing")
    void themeToggleStaysUsableWhileACoverIsSelectedAndFiltered() {
        clickOn(button("#grayButton"));
        clickOn(button("#themeButton"));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(root().getStyleClass()).contains("dark");
        assertThat(track.isGrayscale()).as("cover edit state unaffected").isTrue();
        assertThat(button("#cropButton").isDisable()).isFalse();
        assertThat(find("#coverArt").isVisible()).isTrue();
    }

    @Test
    @Story("Theme switching during cover editing")
    void cropDialogHasItsOwnThemeToggleThatRestylesBothWindows() {
        DialogPane dialog = openCropDialog();
        assertThat(dialog.getStyleClass()).contains("light");

        Button toggle = lookup(".crop-dialog .icon-button").queryButton();
        clickOn(toggle);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(dialog.getStyleClass()).as("dialog follows").contains("dark").doesNotContain("light");
        assertThat(root().getStyleClass()).as("main window follows").contains("dark").doesNotContain("light");
        assertThat(toggle.getText()).isEqualTo("☀");

        clickOn(toggle);
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(dialog.getStyleClass()).contains("light");

        clickOn(dialogButton("Cancel"));
    }
}
