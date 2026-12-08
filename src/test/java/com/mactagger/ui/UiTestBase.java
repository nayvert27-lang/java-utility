package com.mactagger.ui;

import com.mactagger.controller.AppPrefs;
import com.mactagger.controller.MainController;
import com.mactagger.controller.ThemeManager;
import com.mactagger.model.TagData;
import com.mactagger.model.Track;
import com.mactagger.model.Track.Field;
import com.mactagger.service.MetadataService;
import com.mactagger.support.AudioFixtures;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.prefs.BackingStoreException;

/**
 * Запускает настоящее приложение (FXML + CSS + контроллер) в новом окне для каждого теста. По умолчанию
 * набор работает на headless-платформе JavaFX Monocle (см. {@code headless.args} в pom).
 * Настройки уходят в одноразовый узел, а не в настоящие настройки пользователя.
 */
@Tag("ui")
abstract class UiTestBase extends ApplicationTest {

    @TempDir
    Path dir;

    protected MainController controller;
    protected Stage stage;
    protected final FakeChooser chooser = new FakeChooser();

    /** Оформление, с которым стартует приложение. */
    protected ThemeManager.Mode initialMode() {
        return ThemeManager.Mode.LIGHT;
    }

    @Override
    public void start(Stage stage) throws Exception {
        AppPrefs.node().put("appearance", initialMode().name());
        ThemeManager.apply();

        AppPrefs.node().remove("filenameAsTitle");
        AppPrefs.node().remove("defaultAuthor"); // каждый тест начинается с выключенной опции
        FXMLLoader loader = new FXMLLoader(MainController.class.getResource("/com/mactagger/view/main.fxml"));
        Parent root = loader.load();
        controller = loader.getController();
        controller.setChooserGateway(chooser);

        Scene scene = new Scene(root, 1180, 760);
        scene.getStylesheets().add(MainController.class.getResource("/com/mactagger/view/app.css").toExternalForm());
        stage.setScene(scene);
        controller.attach(stage);
        stage.show();
        this.stage = stage;
    }

    @AfterAll
    static void removeScratchPreferences() throws BackingStoreException {
        AppPrefs.node().removeNode();
    }

    // ------------------------------------------------------------------ помощники

    @SuppressWarnings("unchecked")
    protected TableView<Track> table() {
        return (TableView<Track>) lookup("#trackTable").query();
    }

    protected <T extends Node> T find(String query) {
        return lookup(query).query();
    }

    protected Button button(String id) {
        return lookup(id).queryButton();
    }

    protected Label label(String id) {
        return lookup(id).query();
    }

    /** Поля формы по позиции в сетке: Title r0, Artist r1, Album r2, Album Artist r3, Year r4c1, Genre r4c3, Track r5c1, Disc r5c3, Comment r6. */
    protected TextInputControl editor(int row, int col) {
        GridPane grid = find("#formGrid");
        for (Node n : grid.getChildren()) {
            Integer r = GridPane.getRowIndex(n);
            Integer c = GridPane.getColumnIndex(n);
            if (n instanceof TextInputControl t && (r == null ? 0 : r) == row && (c == null ? 0 : c) == col) {
                return t;
            }
        }
        throw new IllegalStateException("no editor at " + row + "," + col);
    }

    protected TextInputControl titleField() {
        return editor(0, 1);
    }

    protected TextInputControl albumField() {
        return editor(2, 1);
    }

    protected TextInputControl yearField() {
        return editor(4, 1);
    }

    protected TextField searchField() {
        return find("#searchField");
    }

    /** Создаёт размеченный файл mp3/wav/flac во временном каталоге теста. */
    protected File audioFile(String base, String ext, String title, String artist, String album) throws Exception {
        File f = AudioFixtures.create(dir, base, ext);
        Map<Field, String> v = new EnumMap<>(Field.class);
        v.put(Field.TITLE, title);
        v.put(Field.ARTIST, artist);
        v.put(Field.ALBUM, album);
        new MetadataService().write(f, new TagData(v, null, false));
        return f;
    }

    /** Четыре трека: Alpha/Beta/Gamma/Delta в форматах mp3, wav и flac. */
    protected List<File> sampleLibrary() throws Exception {
        return List.of(
                audioFile("a-alpha", "mp3", "Alpha Song", "The Firsts", "Album One"),
                audioFile("b-beta", "wav", "Beta Tune", "The Seconds", "Album Two"),
                audioFile("c-gamma", "flac", "Gamma Ray", "The Firsts", "Album Three"),
                audioFile("d-delta", "mp3", "Delta Blues", "Others", "Album Four"));
    }

    /** Импортирует файлы через контроллер и ждёт, пока все они появятся в таблице. */
    protected void load(List<File> files) throws Exception {
        interact(() -> controller.addFiles(files));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> table().getItems().size() == files.size());
        WaitForAsyncUtils.waitForFxEvents();
    }

    protected void select(int... rows) {
        interact(() -> {
            table().getSelectionModel().clearSelection();
            for (int r : rows) {
                table().getSelectionModel().select(r);
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    protected void selectAll() {
        interact(() -> table().getSelectionModel().selectAll());
        WaitForAsyncUtils.waitForFxEvents();
    }

    protected void waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, condition);
        WaitForAsyncUtils.waitForFxEvents();
    }
}
