package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.accessory.BarcodeService;
import com.nordicid.sampleapp.diagnostics.KeyboardMode;
import com.nordicid.sampleapp.reader.ReaderDetails.Accessories;
import com.nordicid.sampleapp.reader.ReaderSession;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;

import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.setUpSpinner;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;

/** The settings of the keyboard mode of a handheld reader. */
public class KeyboardModeController {
    private static final int MAX_VALUE = 0xFFFF;

    @FXML
    private Node card;
    @FXML
    private Node fields;
    @FXML
    private Node barcodePane;
    @FXML
    private CheckBox barcodeBox;
    @FXML
    private Spinner<Integer> barcodeTimeoutSpinner;
    @FXML
    private CheckBox tagBox;
    @FXML
    private Spinner<Integer> tagTimeoutSpinner;
    @FXML
    private Spinner<Integer> maxTagsSpinner;
    @FXML
    private Label messageLabel;

    private ReaderSession session;
    private boolean hasBarcodeReader;
    /** The settings of the reader, or null until they have been read. */
    private KeyboardMode current;

    @FXML
    private void initialize() {
        setUpSpinner(barcodeTimeoutSpinner, BarcodeService.MIN_TIMEOUT_MS, BarcodeService.MAX_TIMEOUT_MS, 500);
        setUpSpinner(tagTimeoutSpinner, 0, MAX_VALUE, 500);
        setUpSpinner(maxTagsSpinner, 0, MAX_VALUE, 1);
    }

    void start(ReaderSession readerSession) {
        session = readerSession;
    }

    void show(Accessories accessories) {
        hasBarcodeReader = accessories.barcodeReader();
        setShown(card, accessories.supported());
        setShown(barcodePane, hasBarcodeReader);
        fields.setDisable(true);
        showMessage(messageLabel, null, false);
    }

    void load() {
        session.runAccessory(KeyboardMode::read).whenComplete((mode, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                show(mode);
            } else {
                showMessage(messageLabel, "Reading the settings failed: " + failure.getMessage(), true);
            }
        }));
    }

    private void show(KeyboardMode mode) {
        current = mode;
        fields.setDisable(false);
        barcodeBox.setSelected(mode.barcodes());
        barcodeTimeoutSpinner.getValueFactory().setValue(mode.barcodeTimeoutMs());
        tagBox.setSelected(mode.tags());
        tagTimeoutSpinner.getValueFactory().setValue(mode.tagTimeoutMs());
        maxTagsSpinner.getValueFactory().setValue(mode.maxTags());
    }

    @FXML
    private void apply() {
        // The user cannot see the barcode settings of a reader that cannot read barcodes, so do not change them.
        KeyboardMode mode = new KeyboardMode(hasBarcodeReader ? barcodeBox.isSelected() : current.barcodes(),
                hasBarcodeReader ? barcodeTimeoutSpinner.getValue() : current.barcodeTimeoutMs(),
                tagBox.isSelected(), tagTimeoutSpinner.getValue(), maxTagsSpinner.getValue());
        boolean restarts = mode.isOn() != current.isOn();
        if (restarts && !Dialogs.confirm(card, "Keyboard mode", "Switching the keyboard mode on or off restarts the"
                + " reader. It can also forget the devices that it is paired with. If it does not connect after that,"
                + " remove it from the Bluetooth settings of the computer and pair it again.", "Apply")) {
            return;
        }
        session.runAccessory(accessories -> {
            mode.write(accessories);
            return null;
        }).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                current = mode;
                showMessage(messageLabel, restarts ? "Settings stored. The reader restarts." : "Settings stored.",
                        false);
            } else {
                showMessage(messageLabel, "The reader did not accept the settings: " + failure.getMessage(), true);
            }
        }));
    }
}
