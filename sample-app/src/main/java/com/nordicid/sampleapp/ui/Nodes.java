package com.nordicid.sampleapp.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;

/** Small helpers that several parts of the window use. */
final class Nodes {
    private Nodes() {
    }

    /** A hidden node must also not take space. */
    static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /** Shows a text, or hides the label if there is none. */
    static void showText(Label label, String text) {
        label.setText(text);
        setShown(label, text != null);
    }

    static Label helpLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("help");
        label.setWrapText(true);
        return label;
    }

    /** Adds a row with a name and a value to a grid, and returns the label of the value. */
    static Label addRow(GridPane grid, String name, String value) {
        Label valueLabel = new Label(value);
        grid.addRow(grid.getRowCount(), helpLabel(name), valueLabel);
        return valueLabel;
    }
}
