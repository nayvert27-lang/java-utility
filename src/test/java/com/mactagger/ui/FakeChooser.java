package com.mactagger.ui;

import com.mactagger.controller.ChooserGateway;
import javafx.stage.Window;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Заменяет нативные диалоги выбора: записывает вызовы и возвращает заготовленные ответы. */
final class FakeChooser implements ChooserGateway {

    final AtomicInteger fileDialogs = new AtomicInteger();
    final AtomicInteger folderDialogs = new AtomicInteger();
    volatile List<File> filesToReturn = new ArrayList<>();
    volatile File folderToReturn;

    @Override
    public List<File> chooseFiles(Window owner, File initialDir) {
        fileDialogs.incrementAndGet();
        return filesToReturn;
    }

    @Override
    public File chooseFolder(Window owner, File initialDir) {
        folderDialogs.incrementAndGet();
        return folderToReturn;
    }
}
