package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.sampleapp.diagnostics.GpioPin;
import com.nordicid.sampleapp.reader.ReaderDetails;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderSession.Command;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;

import java.util.List;

import static com.nordicid.sampleapp.ui.Nodes.helpLabel;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;

/** Shows the GPIO pins of the reader, and switches the outputs. */
public class GpioController {
    @FXML
    private Node card;
    @FXML
    private GridPane grid;
    @FXML
    private Label messageLabel;

    private ReaderSession session;
    /** The connected reader has GPIO pins. */
    private boolean available;

    void start(ReaderSession readerSession) {
        session = readerSession;
        // These events come only from inputs that have been set to send them.
        session.addEventListener(new ReaderEvents() {
            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                if (isGpioEvent(event)) {
                    Platform.runLater(GpioController.this::refresh);
                }
            }
        });
    }

    void show(ReaderDetails reader) {
        available = reader.gpioCount() > 0;
        setShown(card, available);
        grid.getChildren().clear();
        showMessage(messageLabel, null, false);
    }

    @FXML
    void refresh() {
        if (available) {
            runAndShowPins(api -> null);
        }
    }

    private void runAndShowPins(Command<Void> command) {
        session.run(api -> {
            command.run(api);
            return GpioPin.readAll(api);
        }).whenComplete((pins, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                showPins(pins);
                showMessage(messageLabel, null, false);
            } else {
                showMessage(messageLabel, "The command failed: " + failure.getMessage(), true);
            }
        }));
    }

    private void showPins(List<GpioPin> pins) {
        grid.getChildren().clear();
        for (int row = 0; row < pins.size(); row++) {
            GpioPin pin = pins.get(row);
            String name = GpioPin.name(pin.index());
            grid.addRow(row, new Label(name), helpLabel(pin.typeName()), new Label(pin.on() ? "On" : "Off"));
            if (pin.isOutput()) {
                Button button = new Button(pin.on() ? "Switch off" : "Switch on");
                button.getStyleClass().add("small");
                button.setAccessibleText(button.getText() + " " + name);
                button.setOnAction(event -> runAndShowPins(api -> {
                    pin.switchTo(api, !pin.on());
                    return null;
                }));
                grid.add(button, 3, row);
            }
        }
    }
}
