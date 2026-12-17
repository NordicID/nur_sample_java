package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.inventory.TagRecord;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/** A row of the tag table. It stays the same when the tag is read again, so that the table keeps its selection. */
final class TagRow {
    private final ObjectProperty<TagRecord> tag;

    TagRow(TagRecord tag) {
        this.tag = new SimpleObjectProperty<>(tag);
    }

    ObjectProperty<TagRecord> tagProperty() {
        return tag;
    }
}
