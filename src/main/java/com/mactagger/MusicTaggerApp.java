package com.mactagger;

import com.mactagger.controller.MainController;
import com.mactagger.controller.ThemeManager;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;
import java.util.Objects;

public class MusicTaggerApp extends Application {

    private MainController controller;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) throws Exception {
        ThemeManager.apply();

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/mactagger/view/main.fxml"));
        Parent root = loader.load();
        controller = loader.getController();

        Scene scene = new Scene(root, 1180, 760);
        scene.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/mactagger/view/app.css")).toExternalForm());

        stage.setTitle("Mac Music Tagger");
        stage.setMinWidth(860);
        stage.setMinHeight(560);
        stage.setScene(scene);
        controller.attach(stage);
        stage.show();

        // Файлы из командной строки (например, "open -a 'Mac Music Tagger' song.mp3 --args")
        List<File> files = getParameters().getRaw().stream()
                .filter(a -> !a.startsWith("-"))
                .map(File::new)
                .filter(File::exists)
                .toList();
        if (!files.isEmpty()) {
            controller.addFiles(files);
        }
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }
}
