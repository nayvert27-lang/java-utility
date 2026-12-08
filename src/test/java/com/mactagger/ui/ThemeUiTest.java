package com.mactagger.ui;

import com.mactagger.controller.AppPrefs;
import com.mactagger.controller.ThemeManager;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import javafx.application.Application;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("UI")
@Feature("Light / Ableton Dark theme")
class ThemeUiTest extends UiTestBase {

    private static final Color ABLETON_BG = Color.web("#1E1E1E");
    private static final Color ABLETON_CARD = Color.web("#282828");
    private static final Color ABLETON_ORANGE = Color.web("#FF764D");

    private Region root() {
        return (Region) stage.getScene().getRoot();
    }

    private Color firstFill(Region r) {
        return (Color) r.getBackground().getFills().get(0).getFill();
    }

    private void toggle() {
        clickOn(button("#themeButton"));
        WaitForAsyncUtils.waitForFxEvents();
        interact(() -> root().applyCss());
    }

    @Test
    @Story("Light theme")
    void startsInTheSavedLightAppearance() {
        assertThat(root().getStyleClass()).contains("light").doesNotContain("dark");
        assertThat(Application.getUserAgentStylesheet()).contains("cupertino-light");
        assertThat(button("#themeButton").getText()).as("moon offered in light mode").isEqualTo("☾");
    }

    @Test
    @Story("Switching")
    void toggleSwitchesToDarkAndBack() {
        toggle();
        assertThat(root().getStyleClass()).contains("dark").doesNotContain("light");
        assertThat(Application.getUserAgentStylesheet()).contains("cupertino-dark");
        assertThat(button("#themeButton").getText()).isEqualTo("☀");
        assertThat(AppPrefs.node().get("appearance", "")).as("choice is remembered").isEqualTo("DARK");

        toggle();
        assertThat(root().getStyleClass()).contains("light").doesNotContain("dark");
        assertThat(Application.getUserAgentStylesheet()).contains("cupertino-light");
        assertThat(AppPrefs.node().get("appearance", "")).isEqualTo("LIGHT");
    }

    @Test
    @Story("Ableton dark palette")
    void darkThemeUsesTheAbletonNeutralsAndOrangeAccent() {
        toggle();

        assertThat(firstFill(root())).as("window background").isEqualTo(ABLETON_BG);
        Region card = find(".glass-card");
        assertThat(firstFill(card)).as("card surface").isEqualTo(ABLETON_CARD);

        Button save = button("#saveButton");
        assertThat(save.getBackground().getFills().get(1).getFill()).as("primary button").isEqualTo(ABLETON_ORANGE);
        assertThat(save.getTextFill()).as("dark label on orange").isEqualTo(ABLETON_BG);
    }

    @Test
    @Story("Light palette")
    void lightThemeKeepsTheBlueAccentAndNotTheDarkSurfaces() {
        Region card = find(".glass-card");
        assertThat(firstFill(card)).isNotEqualTo(ABLETON_CARD);
        assertThat(firstFill(card).getOpacity()).as("translucent white glass").isLessThan(1.0);
        Button save = button("#saveButton");
        assertThat(save.getBackground().getFills().get(1).getFill()).isEqualTo(Color.web("#007AFF"));
    }

    @Test
    @Story("Match system")
    void appearanceMenuOffersSystemLightAndDark() {
        var menu = ((javafx.scene.control.MenuBar) find("#menuBar")).getMenus().stream()
                .filter(m -> "View".equals(m.getText())).findFirst().orElseThrow();
        assertThat(menu.getItems()).extracting(i -> i.getText())
                .contains("Appearance: Match System", "Appearance: Light", "Appearance: Dark", "Toggle Light / Dark");
    }

    @Test
    @Story("Switching")
    void chosenAppearanceViaMenuItemUpdatesTheToolbarButton() {
        var menu = ((javafx.scene.control.MenuBar) find("#menuBar")).getMenus().stream()
                .filter(m -> "View".equals(m.getText())).findFirst().orElseThrow();
        interact(() -> menu.getItems().stream().filter(i -> "Appearance: Dark".equals(i.getText()))
                .findFirst().orElseThrow().fire());
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(root().getStyleClass()).contains("dark");
        assertThat(button("#themeButton").getText()).isEqualTo("☀");
    }

    @Test
    @Story("Switching")
    void themeSwitchingIsAvailableWithoutAnyTracksOrSelection() {
        assertThat(button("#themeButton").isDisabled()).isFalse();
        assertThat(button("#themeButton").isVisible()).isTrue();
        toggle();
        assertThat(root().getStyleClass()).contains("dark");
    }

    @Test
    @Story("Switching")
    void everyThemeChangeNotifiesListeners() {
        int[] calls = {0};
        ThemeManager.addListener(() -> calls[0]++);
        toggle();
        toggle();
        assertThat(calls[0]).isEqualTo(2);
    }
}
