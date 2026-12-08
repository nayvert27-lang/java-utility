package com.mactagger.ui;

import com.mactagger.model.Track;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import javafx.scene.control.TextInputControl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.io.File;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("UI")
@Feature("Track list, filtering and editor form")
class LibraryUiTest extends UiTestBase {

    private List<File> files;

    @BeforeEach
    void importLibrary() throws Exception {
        files = sampleLibrary();
        load(files);
    }

    private List<String> visibleTitles() {
        return table().getItems().stream().map(t -> t.get(Field.TITLE)).toList();
    }

    // ------------------------------------------------------------------ список и фильтр

    @Test
    @Story("Import")
    void importedTracksAppearWithTheirTags() {
        assertThat(visibleTitles()).containsExactlyInAnyOrder("Alpha Song", "Beta Tune", "Gamma Ray", "Delta Blues");
        assertThat(label("#countLabel").getText()).contains("4 tracks");
        assertThat(table().getSelectionModel().getSelectedItem()).as("first track auto-selected").isNotNull();
    }

    @Test
    @Story("Filtering")
    void filterNarrowsTheListByTitle() {
        clickOn(searchField()).write("beta");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(visibleTitles()).containsExactly("Beta Tune");
    }

    @Test
    @Story("Filtering")
    void filterMatchesArtistAlbumAndFilename() {
        clickOn(searchField()).write("firsts");                 // исполнитель, 2 трека
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(visibleTitles()).containsExactlyInAnyOrder("Alpha Song", "Gamma Ray");

        interact(() -> searchField().setText("album four"));    // альбом
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(visibleTitles()).containsExactly("Delta Blues");

        interact(() -> searchField().setText("c-gamma"));       // имя файла
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(visibleTitles()).containsExactly("Gamma Ray");
    }

    @Test
    @Story("Filtering")
    void clearingTheFilterRestoresEveryTrack() {
        clickOn(searchField()).write("delta");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(table().getItems()).hasSize(1);
        interact(() -> searchField().clear());
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(table().getItems()).hasSize(4);
    }

    @Test
    @Story("Filtering")
    void noMatchShowsAFilterMessageNotTheDropPrompt() {
        clickOn(searchField()).write("zzz");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(table().getItems()).isEmpty();
        var text = find("#tablePlaceholder").lookupAll(".label").stream()
                .map(n -> ((javafx.scene.control.Label) n).getText()).toList();
        assertThat(text).anyMatch(s -> s.contains("No tracks match"));
    }

    // ------------------------------------------------------------------ состояние формы

    @Test
    @Story("Single track form")
    void selectingATrackFillsTheForm() {
        select(0);
        Track t = table().getSelectionModel().getSelectedItem();
        assertThat(titleField().getText()).isEqualTo(t.get(Field.TITLE));
        assertThat(albumField().getText()).isEqualTo(t.get(Field.ALBUM));
        assertThat(label("#selectionLabel").getText()).isEqualTo(t.getFileName());
        assertThat(label("#audioInfoLabel").getText()).contains("44.1 kHz");
    }

    @Test
    @Story("Single track form")
    void typingUpdatesTheTrackMarksItUnsavedAndEnablesSave() {
        select(0);
        assertThat(button("#saveButton").isDisable()).as("nothing to save yet").isTrue();

        clickOn(titleField());
        interact(() -> titleField().selectAll());
        write("Brand New Title");
        WaitForAsyncUtils.waitForFxEvents();

        Track t = table().getSelectionModel().getSelectedItem();
        assertThat(t.get(Field.TITLE)).isEqualTo("Brand New Title");
        assertThat(t.isDirty()).isTrue();
        assertThat(button("#saveButton").isDisable()).isFalse();
        assertThat(button("#saveAllButton").isDisable()).isFalse();
        assertThat(label("#countLabel").getText()).contains("1 unsaved");
    }

    @Test
    @Story("Revert")
    void revertButtonRestoresTheSavedValues() {
        select(0);
        Track t = table().getSelectionModel().getSelectedItem();
        String original = t.get(Field.TITLE);
        interact(() -> titleField().setText("Typo"));
        assertThat(t.isDirty()).isTrue();

        clickOn(button("#revertButton"));
        waitUntilClean(t);

        assertThat(t.get(Field.TITLE)).isEqualTo(original);
        assertThat(titleField().getText()).isEqualTo(original);
        assertThat(label("#countLabel").getText()).doesNotContain("unsaved");
    }

    private void waitUntilClean(Track t) {
        try {
            waitUntil(() -> !t.isDirty());
        } catch (Exception e) {
            throw new AssertionError("track stayed dirty", e);
        }
    }

    @Test
    @Story("Save")
    void saveButtonWritesTheFileAndShowsSuccess() throws Exception {
        select(1);
        Track t = table().getSelectionModel().getSelectedItem();
        interact(() -> titleField().setText("Saved From UI"));

        clickOn(button("#saveButton"));
        waitUntil(() -> !t.isDirty());

        assertThat(new MetadataService().read(t.getFile()).data().get(Field.TITLE)).isEqualTo("Saved From UI");
        assertThat(label("#statusLabel").getText()).contains("Saved 1 file");
        assertThat(button("#saveButton").isDisable()).isTrue();
    }

    @Test
    @Story("Batch editing")
    void multiSelectShowsMultipleValuesForFieldsThatDiffer() {
        selectAll();
        assertThat(label("#selectionLabel").getText()).isEqualTo("4 tracks selected");
        assertThat(titleField().getText()).isEmpty();
        assertThat(titleField().getPromptText()).contains("Multiple values");
        assertThat(albumField().getPromptText()).contains("Multiple values");
        assertThat(yearField().getPromptText()).doesNotContain("Multiple");   // все пустые = одинаковые
    }

    @Test
    @Story("Batch editing")
    void yearTypedOnAllTracksIsAppliedToAllAndSavedWithSaveAll() throws Exception {
        selectAll();

        Allure.step("Type 2024 in Year", () -> {
            clickOn(yearField()).write("2024");
            WaitForAsyncUtils.waitForFxEvents();
        });
        assertThat(table().getItems()).allMatch(t -> t.get(Field.YEAR).equals("2024") && t.isDirty());
        assertThat(table().getItems()).extracting(t -> t.get(Field.TITLE)).as("titles untouched")
                .containsExactlyInAnyOrder("Alpha Song", "Beta Tune", "Gamma Ray", "Delta Blues");
        assertThat(label("#countLabel").getText()).contains("4 unsaved");

        Allure.step("Save All", () -> clickOn(button("#saveAllButton")));
        waitUntil(() -> table().getItems().stream().noneMatch(Track::isDirty));

        MetadataService service = new MetadataService();
        for (File f : files) {
            assertThat(service.read(f).data().get(Field.YEAR)).as(f.getName()).isEqualTo("2024");
        }
    }

    @Test
    @Story("Batch editing")
    void editingOneFieldOfAMultiSelectionLeavesOtherFieldsAlone() throws Exception {
        selectAll();
        interact(() -> albumField().setText("Compilation"));
        assertThat(table().getItems()).allMatch(t -> t.get(Field.ALBUM).equals("Compilation"));
        assertThat(table().getItems()).extracting(t -> t.get(Field.ARTIST))
                .containsExactlyInAnyOrder("The Firsts", "The Seconds", "The Firsts", "Others");
    }

    @Test
    @Story("Auto-fill")
    void autoFillFromFilenameFillsTitleArtistAndTrack() throws Exception {
        File f = audioFile("03 - Daft Punk - One More Time", "mp3", "", "", "");
        interact(() -> controller.addFiles(List.of(f)));
        waitUntil(() -> table().getItems().size() == 5);
        Track added = table().getItems().stream().filter(t -> t.getFile().equals(f)).findFirst().orElseThrow();
        interact(() -> table().getSelectionModel().clearAndSelect(table().getItems().indexOf(added)));
        WaitForAsyncUtils.waitForFxEvents();

        interact(() -> ((javafx.scene.control.ScrollPane) find("#editorScroll")).setVvalue(1.0));   // Apply находится ниже границы видимой области
        WaitForAsyncUtils.waitForFxEvents();
        clickOn(lookup(".button").match(b -> b instanceof javafx.scene.control.Button bt
                && bt.getText() != null && bt.getText().startsWith("Apply")).queryButton());
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(added.get(Field.ARTIST)).isEqualTo("Daft Punk");
        assertThat(added.get(Field.TITLE)).isEqualTo("One More Time");
        assertThat(added.get(Field.TRACK)).isEqualTo("3");
        assertThat(titleField().getText()).isEqualTo("One More Time");
    }

    @Test
    @Story("Validation")
    void trackNumberFieldRejectsLetters() {
        select(0);
        TextInputControl track = editor(5, 1);
        clickOn(track).write("a1b2");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(track.getText()).isEqualTo("12");
    }

    // ------------------------------------------------------------------ имя файла как название

    private javafx.scene.control.CheckBox titleCheck() {
        return find("#useFilenameTitle");
    }

    @Test
    @Story("Filename as title")
    void checkboxSetsTitleFromFilenameWithoutExtensionForAllTracks() {
        interact(() -> titleCheck().setSelected(true));
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(table().getItems()).allSatisfy(t ->
                assertThat(t.get(Field.TITLE)).isEqualTo(t.getFileName().substring(0, t.getFileName().lastIndexOf('.'))));
        assertThat(table().getItems()).allMatch(Track::isDirty);
    }

    @Test
    @Story("Filename as title")
    void checkboxAlsoAppliesToTracksImportedLater() throws Exception {
        interact(() -> titleCheck().setSelected(true));
        File extra = audioFile("Late Arrival", "wav", "Wrong Title", "X", "Y");
        interact(() -> controller.addFiles(List.of(extra)));
        WaitForAsyncUtils.waitFor(15, java.util.concurrent.TimeUnit.SECONDS, () -> table().getItems().size() == 5);
        assertThat(table().getItems().stream().filter(t -> t.getFile().equals(extra)).findFirst().orElseThrow()
                .get(Field.TITLE)).isEqualTo("Late Arrival");
    }

    // ------------------------------------------------------------------ значения по умолчанию

    @Test
    @Story("Defaults")
    void untitledTrackDefaultsToFilenameAndArtistToDefaultAuthor() throws Exception {
        com.mactagger.controller.AppPrefs.node().put("defaultAuthor", "Default Author");
        try {
            File bare = audioFile("Plain Name", "wav", "", "", "");
            interact(() -> controller.addFiles(List.of(bare)));
            WaitForAsyncUtils.waitFor(15, java.util.concurrent.TimeUnit.SECONDS, () -> table().getItems().size() == 5);
            Track t = table().getItems().stream().filter(x -> x.getFile().equals(bare)).findFirst().orElseThrow();
            assertThat(t.get(Field.TITLE)).isEqualTo("Plain Name");
            assertThat(t.get(Field.ARTIST)).isEqualTo("Default Author");
            // существующие теги никогда не перезаписываются
            assertThat(table().getItems().get(0).get(Field.ARTIST)).isNotEqualTo("Default Author");
            // по-прежнему можно редактировать и очищать
            interact(() -> t.edit(Field.ARTIST, ""));
            assertThat(t.get(Field.ARTIST)).isEmpty();
        } finally {
            com.mactagger.controller.AppPrefs.node().remove("defaultAuthor");
        }
    }
}
