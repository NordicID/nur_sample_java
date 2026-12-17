package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.sampleapp.accessory.BarcodeResult;
import com.nordicid.sampleapp.accessory.BarcodeService;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;

import java.util.concurrent.CompletableFuture;

import static com.nordicid.sampleapp.ui.Nodes.addColumn;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.setUpSpinner;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;
import static com.nordicid.sampleapp.ui.Nodes.showResult;

/** The barcode pane: reads barcodes with the button or the trigger of the reader, and lists them. */
public class BarcodeController {
    private static final int BEEP_MS = 100;
    private static final int VIBRATION_MS = 200;

    /** What the trigger does while this pane is open. */
    private enum TriggerAction {
        READ_BARCODE("Read barcode"),
        RUN_INVENTORY("Run inventory"),
        NOTHING("Do nothing");

        private final String label;

        TriggerAction(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** A barcode in the list. */
    private record BarcodeRow(String text, int reads, long lastRead) {
    }

    @FXML
    private Spinner<Integer> timeoutSpinner;
    @FXML
    private CheckBox aimBox;
    @FXML
    private Button readButton;
    @FXML
    private Button cancelButton;
    @FXML
    private Label stateBadge;
    @FXML
    private Label lastBarcode;
    @FXML
    private Label messageLabel;
    @FXML
    private TableView<BarcodeRow> table;
    @FXML
    private ComboBox<TriggerAction> triggerBox;
    @FXML
    private CheckBox beepBox;
    @FXML
    private CheckBox vibrateBox;
    @FXML
    private ComboBox<String> encodingBox;

    private ReaderSession session;
    private InventoryService inventory;
    private BarcodeService service;
    private boolean open;
    private boolean reading;

    @FXML
    private void initialize() {
        setUpSpinner(timeoutSpinner, BarcodeService.MIN_TIMEOUT_MS, BarcodeService.MAX_TIMEOUT_MS, 500);
        timeoutSpinner.getValueFactory().setValue(5000);
        triggerBox.getItems().setAll(TriggerAction.values());
        triggerBox.setValue(TriggerAction.READ_BARCODE);
        encodingBox.getItems().setAll("UTF-8", "ISO-8859-1", "Shift_JIS", "GB18030");
        encodingBox.setValue("UTF-8");

        addColumn(table, "Barcode", 330, BarcodeRow::text);
        addColumn(table, "Length", 70, row -> row.text().length());
        addColumn(table, "Reads", 70, BarcodeRow::reads);
        addColumn(table, "Last read", 110, row -> Nodes.formatTime(row.lastRead()));
        showReading(false);
        showState("Ready", "badge-secondary",
                "Point the reader at a barcode, and select Read barcode or press the trigger.");
    }

    void start(ReaderSession readerSession, InventoryService inventoryService) {
        session = readerSession;
        inventory = inventoryService;
        service = new BarcodeService(session);
        triggerBox.setOnAction(event -> selectTriggerAction());
        session.addEventListener(new ReaderEvents() {
            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                if (isTriggerEvent(event)) {
                    boolean pressed = isOn(event);
                    Platform.runLater(() -> handleTrigger(pressed));
                }
            }
        });
    }

    void show(ReaderStatus status) {
        if (!status.isConnected()) {
            aimBox.setSelected(false);
        }
        setShown(vibrateBox, status.isConnected() && status.details().accessories().vibrator());
    }

    /** Tells if the user sees this pane. */
    void setOpen(boolean nowOpen) {
        if (open && !nowOpen) {
            service.cancel();
            if (aimBox.isSelected()) {
                aimBox.setSelected(false);
                switchAimingLight();
            }
        }
        open = nowOpen;
        selectTriggerAction();
    }

    private void selectTriggerAction() {
        inventory.setTriggerEnabled(!open || triggerBox.getValue() == TriggerAction.RUN_INVENTORY);
    }

    /** The reader reads for as long as the trigger is pressed. */
    private void handleTrigger(boolean pressed) {
        if (!open || triggerBox.getValue() != TriggerAction.READ_BARCODE) {
            return;
        }
        if (pressed) {
            read();
        } else {
            cancel();
        }
    }

    @FXML
    private void read() {
        if (reading) {
            return;
        }
        showReading(true);
        showState("Reading", "badge-info", "Point the reader at a barcode.");
        inventory.pause(); // the reader does only one of them at a time
        service.read(timeoutSpinner.getValue(), encodingBox.getValue())
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    inventory.resume();
                    showReading(false);
                    if (failure == null) {
                        show(result);
                    } else {
                        showState("Failed", "badge-danger", "The barcode was not read: " + failure.getMessage());
                    }
                }));
    }

    @FXML
    private void cancel() {
        service.cancel();
    }

    private void show(BarcodeResult result) {
        switch (result.outcome()) {
            case READ -> {
                lastBarcode.setText(result.text());
                showState("Read", "badge-success", "Point the reader at the next barcode.");
                addToList(result.text());
                confirmRead();
            }
            case NOT_FOUND -> showState("No barcode found", "badge-warning",
                    "Move the reader closer or farther away, and try again.");
            case CANCELLED -> showState("Cancelled", "badge-secondary", "Nothing was read.");
        }
    }

    /** The newest barcode is the first one. Reading the same one again only counts it. */
    private void addToList(String text) {
        BarcodeRow earlier = table.getItems().stream().filter(row -> row.text().equals(text)).findFirst().orElse(null);
        table.getItems().remove(earlier);
        table.getItems().add(0, new BarcodeRow(text, earlier == null ? 1 : earlier.reads() + 1,
                System.currentTimeMillis()));
    }

    private void confirmRead() {
        boolean beep = beepBox.isSelected();
        boolean vibrate = vibrateBox.isVisible() && vibrateBox.isSelected();
        showProblem("The reader did not beep or vibrate", session.runAccessory(accessories -> {
            if (beep) {
                accessories.beepAsync(BEEP_MS);
            }
            if (vibrate) {
                accessories.vibrate(VIBRATION_MS);
            }
            return null;
        }));
    }

    @FXML
    private void switchAimingLight() {
        showProblem("The aiming light did not change", service.setAimingLight(aimBox.isSelected()));
    }

    private void showProblem(String problem, CompletableFuture<Void> command) {
        showResult(command, done -> { }, messageLabel, problem);
    }

    @FXML
    private void clear() {
        table.getItems().clear();
    }

    private void showReading(boolean nowReading) {
        reading = nowReading;
        setShown(readButton, !reading);
        setShown(cancelButton, reading);
        aimBox.setDisable(reading);
    }

    private void showState(String state, String badge, String message) {
        Nodes.showBadge(stateBadge, state, badge);
        showMessage(messageLabel, message, false);
    }
}
