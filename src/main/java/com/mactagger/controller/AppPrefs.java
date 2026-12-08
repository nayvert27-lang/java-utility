package com.mactagger.controller;

import java.util.prefs.Preferences;

/**
 * Узел постоянных настроек приложения. Тесты переключают его на одноразовый узел через
 * {@code -Dmactagger.prefs.node=/com/mactagger/test}, чтобы не трогать настоящие настройки пользователя.
 */
public final class AppPrefs {

    public static final String NODE_PROPERTY = "mactagger.prefs.node";
    private static final String DEFAULT_NODE = "/com/mactagger/controller";

    private AppPrefs() {
    }

    public static Preferences node() {
        return Preferences.userRoot().node(System.getProperty(NODE_PROPERTY, DEFAULT_NODE));
    }
}
