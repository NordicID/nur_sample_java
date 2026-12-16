package com.nordicid.sampleapp.ui;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

/** The main window: the header, the sidebar, the tabs and the status bar. */
public class MainController {
    /** Selects the dark colours in {@code brady.css}. */
    private static final String DARK_THEME = "dark";

    @FXML
    private Parent root;
    @FXML
    private Button themeButton;

    @FXML
    private void initialize() {
        showThemeButton(false);
    }

    @FXML
    private void switchTheme() {
        boolean dark = !root.getStyleClass().contains(DARK_THEME);
        if (dark) {
            root.getStyleClass().add(DARK_THEME);
        } else {
            root.getStyleClass().remove(DARK_THEME);
        }
        showThemeButton(dark);
    }

    /** The button shows the theme that it switches to. */
    private void showThemeButton(boolean dark) {
        themeButton.setText(dark ? "Light theme" : "Dark theme");
        themeButton.setGraphic(new FontIcon(dark ? FontAwesomeSolid.SUN : FontAwesomeSolid.MOON));
    }
}
