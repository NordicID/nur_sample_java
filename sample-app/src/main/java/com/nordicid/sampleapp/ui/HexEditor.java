package com.nordicid.sampleapp.ui;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/** Shows the content of a memory bank, with a field for each word of 2 bytes. */
final class HexEditor extends GridPane {
    private static final int WORDS_PER_ROW = 8;
    private static final int DIGITS_PER_WORD = 4;
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    private final List<TextField> fields = new ArrayList<>();
    private final ReadOnlyBooleanWrapper changed = new ReadOnlyBooleanWrapper();
    private byte[] original = {};

    HexEditor() {
        setHgap(6);
        setVgap(6);
    }

    void show(byte[] content, boolean editable) {
        original = content;
        fields.clear();
        getChildren().clear();
        String digits = HEX.formatHex(content);
        for (int word = 0; word < content.length / 2; word++) {
            int row = word / WORDS_PER_ROW;
            if (word % WORDS_PER_ROW == 0) {
                Label address = new Label(String.valueOf(word));
                address.getStyleClass().addAll("help", "mono");
                address.setMinWidth(36);
                add(address, 0, row);
            }
            TextField field = field(word, digits.substring(word * DIGITS_PER_WORD, (word + 1) * DIGITS_PER_WORD));
            field.setEditable(editable);
            fields.add(field);
            add(field, 1 + word % WORDS_PER_ROW, row);
        }
        update();
    }

    private TextField field(int word, String digits) {
        TextField field = new TextField(digits);
        field.getStyleClass().addAll("mono", "word");
        field.setAccessibleText("Word " + word);
        field.setTextFormatter(new TextFormatter<>(change -> {
            change.setText(change.getText().toUpperCase(Locale.ROOT));
            return change.getControlNewText().matches("[0-9A-F]{0," + DIGITS_PER_WORD + "}") ? change : null;
        }));
        field.textProperty().addListener((property, before, now) -> {
            field.getStyleClass().remove("changed");
            if (!now.equals(digits)) {
                field.getStyleClass().add("changed");
            }
            update();
        });
        return field;
    }

    private void update() {
        boolean complete = fields.stream().allMatch(field -> field.getLength() == DIGITS_PER_WORD);
        changed.set(complete && fields.stream().anyMatch(field -> field.getStyleClass().contains("changed")));
    }

    /** True if there are changes, and all words are complete. */
    ReadOnlyBooleanProperty changedProperty() {
        return changed.getReadOnlyProperty();
    }

    /** The content before the changes. */
    byte[] getOriginal() {
        return original;
    }

    byte[] getContent() {
        StringBuilder digits = new StringBuilder();
        fields.forEach(field -> digits.append(field.getText()));
        return HEX.parseHex(digits);
    }
}
