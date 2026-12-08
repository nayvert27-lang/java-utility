package com.mactagger.ui;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import javafx.event.Event;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.File;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("UI")
@Feature("Clickable empty-state drop zone")
class EmptyStateDropZoneUiTest extends UiTestBase {

    private Region zone() {
        return find("#emptyPane");
    }

    private static boolean isVisibleTint(Region r) {
        if (r.getBackground() == null || r.getBackground().getFills().isEmpty()) {
            return false;
        }
        Paint p = r.getBackground().getFills().get(0).getFill();
        return p instanceof Color c && c.getOpacity() > 0.01;
    }

    @Test
    @Story("Appearance")
    void emptyStateShowsTheDropMessage() {
        assertThat(zone().isVisible()).isTrue();
        assertThat(label("#emptyTitle").getText()).isEqualTo("Drop audio files or folders here");
        assertThat(label("#emptySubtitle").getText()).contains("click to browse");
    }

    @Test
    @Story("Hover feedback")
    void zoneShowsAHandCursor() {
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> zone().applyCss());
        assertThat(zone().getStyleClass()).contains("clickable");
        assertThat(zone().getCursor()).isEqualTo(Cursor.HAND);
    }

    @Test
    @Story("Hover feedback")
    void zoneGetsASubtleHighlightOnHover() {
        interact(() -> zone().applyCss());
        assertThat(isVisibleTint(zone())).as("no tint before hover").isFalse();

        moveTo(zone());
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> zone().applyCss());

        assertThat(zone().isHover()).isTrue();
        assertThat(isVisibleTint(zone())).as("tint while hovered").isTrue();
    }

    @Test
    @Story("Click opens file picker")
    void clickingTheZoneOpensTheFilePicker() throws Exception {
        List<File> files = sampleLibrary();
        chooser.filesToReturn = files.subList(0, 2);

        clickOn(zone());
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(chooser.fileDialogs.get()).isEqualTo(1);
        assertThat(chooser.folderDialogs.get()).isZero();
        waitUntil(() -> table().getItems().size() == 2);
        assertThat(table().getItems()).extracting(t -> t.getFileName()).containsExactly("a-alpha.mp3", "b-beta.wav");
    }

    @Test
    @Story("Click opens folder picker")
    void altClickOpensTheFolderPicker() throws Exception {
        sampleLibrary();
        chooser.folderToReturn = dir.toFile();

        // синтетический ⌥-клик: клавиши-модификаторы ненадёжны на headless-роботе
        interact(() -> Event.fireEvent(zone(), new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                MouseButton.PRIMARY, 1, false, false, true, false, true, false, false, true, false, false, null)));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(chooser.folderDialogs.get()).isEqualTo(1);
        assertThat(chooser.fileDialogs.get()).isZero();
        waitUntil(() -> table().getItems().size() == 4);
    }

    @Test
    @Story("Click opens file picker")
    void theTrackListPlaceholderIsClickableToo() {
        clickOn("#tablePlaceholder");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(chooser.fileDialogs.get()).isEqualTo(1);
    }

    @Test
    @Story("Cancelling")
    void cancellingThePickerChangesNothing() {
        chooser.filesToReturn = List.of();     // пользователь нажал «Отмена»
        clickOn(zone());
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(chooser.fileDialogs.get()).isEqualTo(1);
        assertThat(table().getItems()).isEmpty();
        assertThat(zone().isVisible()).isTrue();
    }

    @Test
    @Story("Only while empty")
    void zoneStopsBeingClickableOnceTracksAreLoaded() throws Exception {
        load(sampleLibrary());
        assertThat(zone().getStyleClass()).doesNotContain("clickable");

        // фильтр без результатов показывает заглушку, которая НЕ должна открывать выбор файлов
        clickOn(searchField()).write("zzz-no-match");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(table().getItems()).isEmpty();
        assertThat(find("#tablePlaceholder").isVisible()).isTrue();
        clickOn("#tablePlaceholder");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(chooser.fileDialogs.get()).isZero();
    }

    @Test
    @Story("Click opens file picker")
    void toolbarAddFilesUsesTheSamePicker() {
        clickOn(lookup(".button").match(b -> b instanceof javafx.scene.control.Button bt
                && bt.getText() != null && bt.getText().contains("Add Files")).queryButton());
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(chooser.fileDialogs.get()).isEqualTo(1);
    }
}
