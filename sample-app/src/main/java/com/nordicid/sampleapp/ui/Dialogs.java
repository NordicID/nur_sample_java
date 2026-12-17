package com.nordicid.sampleapp.ui;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.layout.Region;

/** Helpers for dialogs. */
final class Dialogs {
    private static final double CONFIRM_WIDTH = 480;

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
        alert.setTitle(title);
        alert.setHeaderText(title);
        useStyleOf(owner, alert);
        alert.getDialogPane().setPrefWidth(CONFIRM_WIDTH);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE); // or a long text is cut off
        return alert.showAndWait().filter(answer -> answer == go).isPresent();
    }

    /** A dialog is a window of its own, so it needs the styles and the theme of the main window. */
    static void useStyleOf(Node owner, Dialog<?> dialog) {
        dialog.initOwner(owner.getScene().getWindow());
        Parent root = owner.getScene().getRoot();
        dialog.getDialogPane().getStylesheets().setAll(root.getStylesheets());
        if (root.getStyleClass().contains(MainController.DARK_THEME)) {
            dialog.getDialogPane().getStyleClass().add(MainController.DARK_THEME);
        }
    }
}
