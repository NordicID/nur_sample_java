package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.eventlog.EventLog;
import com.nordicid.sampleapp.eventlog.EventLog.Entry;
import com.nordicid.sampleapp.eventlog.EventLog.Type;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.reader.ReaderSession;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import static com.nordicid.sampleapp.ui.Nodes.addColumn;

/** The event log pane: what has happened since the application was started, with the newest line at the bottom. */
public class EventLogController {
    private static final int MAX_LINES = 1000;

    @FXML
    private TextField searchField;
    @FXML
    private HBox typePane;
    @FXML
    private CheckBox followBox;
    @FXML
    private TableView<Entry> table;

    private final ObservableList<Entry> entries = FXCollections.observableArrayList();
    private final FilteredList<Entry> shownEntries = new FilteredList<>(entries);
    private final Set<Type> shownTypes = EnumSet.allOf(Type.class);

    @FXML
    private void initialize() {
        for (Type type : Type.values()) {
            CheckBox box = new CheckBox(type.label());
            box.setSelected(true);
            box.setOnAction(event -> {
                if (box.isSelected()) {
                    shownTypes.add(type);
                } else {
                    shownTypes.remove(type);
                }
                filter();
            });
            typePane.getChildren().add(box);
        }
        searchField.textProperty().addListener(property -> filter());
        followBox.setOnAction(event -> showNewest());

        addColumn(table, "Time", 110, entry -> Nodes.formatTime(entry.time()));
        addColumn(table, "Type", 110, entry -> entry.type().label());
        addColumn(table, "Event", 640, Entry::text);
        table.getColumns().forEach(column -> column.setSortable(false)); // the order is the order of the events
        table.setItems(shownEntries);
    }

    void start(ReaderSession session, InventoryService inventory) {
        new EventLog(session, inventory, entry -> Platform.runLater(() -> add(entry)));
    }

    private void add(Entry entry) {
        if (entries.size() == MAX_LINES) {
            entries.remove(0);
        }
        entries.add(entry);
        showNewest();
    }

    private void showNewest() {
        if (followBox.isSelected() && !shownEntries.isEmpty()) {
            table.scrollTo(shownEntries.size() - 1);
        }
    }

    private void filter() {
        String search = searchField.getText().toLowerCase(Locale.ROOT);
        shownEntries.setPredicate(entry -> shownTypes.contains(entry.type())
                && entry.text().toLowerCase(Locale.ROOT).contains(search));
        showNewest();
    }

    @FXML
    private void clear() {
        entries.clear();
    }
}
