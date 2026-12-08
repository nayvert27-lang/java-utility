package com.mactagger;

/**
 * Обычный главный класс, не наследующий {@link javafx.application.Application}.
 * Запуск через него позволяет JavaFX работать из classpath (module-info не нужен),
 * что упрощает упаковку jpackage.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        // AWT нужен только для ImageIO/BufferedImage; не даём ему запускать второй UI-тулкит macOS.
        System.setProperty("java.awt.headless", "true");
        System.setProperty("apple.awt.application.name", "Mac Music Tagger");
        MusicTaggerApp.main(args);
    }
}
