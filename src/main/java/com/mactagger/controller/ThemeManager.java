package com.mactagger.controller;

import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import javafx.application.Application;
import javafx.scene.Node;

import java.io.BufferedReader;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Светлое / тёмное / системное оформление. Использует темы Cupertino из AtlantaFX (ближайшие к элементам
 * macOS) и помечает корень сцены стилевым классом {@code light} или {@code dark}, который
 * {@code app.css} использует для оттенков «стекла».
 */
public final class ThemeManager {

    public enum Mode {SYSTEM, LIGHT, DARK}

    private static final CupertinoLight LIGHT = new CupertinoLight();
    private static final CupertinoDark DARK = new CupertinoDark();

    private static Node root;
    /** Дополнительные корни (панели диалогов…), которые должны следовать за сменой темы, пока открыты. */
    private static final List<WeakReference<Node>> STYLED = new ArrayList<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();

    private ThemeManager() {
    }

    public static Mode mode() {
        try {
            return Mode.valueOf(AppPrefs.node().get("appearance", Mode.SYSTEM.name()));
        } catch (IllegalArgumentException e) {
            return Mode.SYSTEM;
        }
    }

    /** Что реально показывается сейчас (разрешает SYSTEM). */
    public static boolean isDark() {
        return switch (mode()) {
            case DARK -> true;
            case LIGHT -> false;
            case SYSTEM -> systemIsDark();
        };
    }

    public static void setMode(Mode mode) {
        AppPrefs.node().put("appearance", mode.name());
        apply();
    }

    /** Регистрирует корень сцены для пометки классом темы и применяет текущую тему. */
    public static void install(Node sceneRoot) {
        root = sceneRoot;
        apply();
    }

    /** Помечает дополнительный корень, например панель диалога, и синхронизирует его при последующих сменах темы. */
    public static void style(Node node) {
        retag(node);
        STYLED.removeIf(r -> r.get() == null);
        if (STYLED.stream().noneMatch(r -> r.get() == node)) {
            STYLED.add(new WeakReference<>(node));
        }
    }

    /** Вызывается после каждой смены темы (из любого окна) в потоке FX. */
    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    private static void retag(Node node) {
        node.getStyleClass().removeAll("light", "dark");
        node.getStyleClass().add(isDark() ? "dark" : "light");
    }

    /** Применяет таблицу стилей user-agent; вызывайте и до показа окна, и при смене темы. */
    public static void apply() {
        Application.setUserAgentStylesheet((isDark() ? DARK : LIGHT).getUserAgentStylesheet());
        if (root != null) {
            retag(root);
        }
        for (WeakReference<Node> r : List.copyOf(STYLED)) {
            Node n = r.get();
            if (n != null) {
                retag(n);
            }
        }
        LISTENERS.forEach(Runnable::run);
    }

    private static boolean systemIsDark() {
        try {
            Process p = new ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle")
                    .redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line = r.readLine();
                p.waitFor();
                return line != null && line.trim().equalsIgnoreCase("Dark");
            }
        } catch (Exception e) {
            return true; // не macOS или нельзя прочитать: возвращаемся к исходному тёмному виду
        }
    }
}
