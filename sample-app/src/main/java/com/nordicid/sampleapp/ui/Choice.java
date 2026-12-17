package com.nordicid.sampleapp.ui;

import javafx.scene.control.ComboBox;

/** A value of a reader setting, and its name in a list. */
record Choice(int value, String label) {

    /** Selects a value. One that is not in the list, for example of a newer reader, is added to it. */
    static void select(ComboBox<Choice> box, int value) {
        Choice choice = box.getItems().stream().filter(item -> item.value() == value).findFirst().orElse(null);
        if (choice == null) {
            choice = new Choice(value, String.valueOf(value));
            box.getItems().add(choice);
        }
        box.setValue(choice);
    }

    @Override
    public String toString() {
        return label;
    }
}
