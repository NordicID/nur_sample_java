package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.inventory.TagRecord;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.ProgressBarTableCell;
import javafx.scene.input.KeyCode;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Shows the tags of the inventory in a table, and keeps its selection, order and scroll position. */
final class TagTable {
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault());

    private final TableView<TagRow> table;
    private final TableColumn<TagRow, String> dataColumn;
    /** The rows in the order in which the tags were found. The user can sort the table differently. */
    private final List<TagRow> rows = new ArrayList<>();

    /** @param open is called with the tag that the user wants to inspect */
    TagTable(TableView<TagRow> table, Consumer<TagRecord> open) {
        this.table = table;
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && selectedTag() != null) {
                open.accept(selectedTag());
            }
        });
        table.setRowFactory(view -> {
            TableRow<TagRow> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    open.accept(row.getItem().tagProperty().get());
                }
            });
            return row;
        });
        addColumn("EPC", 210, TagRecord::epc);
        dataColumn = addColumn("Data", 130, TagTable::dataOf);
        addColumn("PC", 50, TagRecord::pc, "%04X"::formatted);
        addColumn("RSSI", 52, TagRecord::rssi);
        addColumn("Avg", 46, tag -> Math.round(tag.averageRssi()));
        addColumn("Min", 46, TagRecord::minRssi);
        addColumn("Max", 46, TagRecord::maxRssi);
        addColumn("Signal", 80, tag -> tag.signal() / 100.0).setCellFactory(ProgressBarTableCell.forTableColumn());
        addColumn("Reads", 60, TagRecord::reads);
        addColumn("Antenna", 90, TagRecord::antenna);
        addColumn("Last seen", 100, TagRecord::lastSeen, TagTable::formatTime);
    }

    static String formatTime(long milliseconds) {
        return TIME.format(Instant.ofEpochMilli(milliseconds));
    }

    /** The selected tag, or null. */
    TagRecord selectedTag() {
        TagRow row = table.getSelectionModel().getSelectedItem();
        return row == null ? null : row.tagProperty().get();
    }

    /** The TID from FastID, and the memory that the reader is set to read. Usually only one of them is in use. */
    private static String dataOf(TagRecord tag) {
        return (tag.tid() + " " + tag.data()).trim();
    }

    private <T> TableColumn<TagRow, T> addColumn(String title, double width, Function<TagRecord, T> value) {
        TableColumn<TagRow, T> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> cell.getValue().tagProperty().map(value));
        table.getColumns().add(column);
        return column;
    }

    /** Formats only the cells that are visible. Sorting would otherwise format every value many times. */
    private <T> void addColumn(String title, double width, Function<TagRecord, T> value,
                               Function<T, String> format) {
        addColumn(title, width, value).setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : format.apply(item));
            }
        });
    }

    /** @param tags the tags in the order in which they were found */
    void show(List<TagRecord> tags) {
        if (!startsWithRows(tags)) { // the inventory has been cleared
            rows.clear();
            table.getItems().clear();
        }
        dataColumn.setVisible(tags.stream().anyMatch(tag -> !dataOf(tag).isEmpty()));
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).tagProperty().set(tags.get(i));
        }
        List<TagRow> newRows = tags.stream().skip(rows.size()).map(TagRow::new).toList();
        rows.addAll(newRows);
        table.getItems().addAll(newRows);
        if (!table.getSortOrder().isEmpty()) {
            table.sort();
        }
    }

    private boolean startsWithRows(List<TagRecord> tags) {
        if (tags.size() < rows.size()) {
            return false;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).tagProperty().get().epc().equals(tags.get(i).epc())) {
                return false;
            }
        }
        return true;
    }
}
