package com.nordicid.sampleapp.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;

/** Questions to the user. */
final class Dialogs {
    private Dialogs() {
    }

    /**
     * Asks before something that cannot be undone easily.
     *
     * @param owner  a node of the window that the question belongs to
     * @param action the name of the action, for the button
     * @return true if the user wants to go on
     */
    static boolean confirm(Node owner, String title, String text, String action) {
        ButtonType go = new ButtonType(action, ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, go, ButtonType.CANCEL);
        alert.initOwner(owner.getScene().getWindow());
        alert.setTitle(title);
        alert.setHeaderText(title);

        // A dialog is a window of its own, so it needs the styles and the theme of the main window.
        Parent root = owner.getScene().getRoot();
        alert.getDialogPane().getStylesheets().setAll(root.getStylesheets());
        if (root.getStyleClass().contains(MainController.DARK_THEME)) {
            alert.getDialogPane().getStyleClass().add(MainController.DARK_THEME);
        }
        return alert.showAndWait().filter(answer -> answer == go).isPresent();
    }
}
