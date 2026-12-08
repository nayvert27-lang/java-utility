package com.mactagger.controller;

import com.mactagger.service.MetadataService;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.List;

/**
 * Шов вокруг нативных диалогов выбора файла и папки: приложение использует {@link #NATIVE}; UI-тесты
 * подставляют заглушку, чтобы клик по зоне сброса проверялся без блокирующего диалога ОС.
 */
public interface ChooserGateway {

    /** @return выбранные файлы или пустой список, если выбор отменён */
    List<File> chooseFiles(Window owner, File initialDir);

    /** @return выбранная папка или {@code null}, если выбор отменён */
    File chooseFolder(Window owner, File initialDir);

    ChooserGateway NATIVE = new ChooserGateway() {
        @Override
        public List<File> chooseFiles(Window owner, File initialDir) {
            FileChooser fc = new FileChooser();
            fc.setTitle("Add Audio Files");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Audio files",
                    MetadataService.SUPPORTED_EXTENSIONS.stream().map(e -> "*." + e).toList()));
            if (initialDir != null) {
                fc.setInitialDirectory(initialDir);
            }
            List<File> files = fc.showOpenMultipleDialog(owner);
            return files == null ? List.of() : files;
        }

        @Override
        public File chooseFolder(Window owner, File initialDir) {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Add Folder");
            if (initialDir != null) {
                dc.setInitialDirectory(initialDir);
            }
            return dc.showDialog(owner);
        }
    };
}
