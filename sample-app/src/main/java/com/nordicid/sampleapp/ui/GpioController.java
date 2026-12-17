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
import java.util.concurrent.atomic.AtomicBoolean;

import static com.nordicid.sampleapp.ui.Nodes.helpLabel;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;
import static com.nordicid.sampleapp.ui.Nodes.showResult;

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
    private boolean open;
    /** A refresh waits for its turn. An input can change much faster than the reader answers. */
    private final AtomicBoolean refreshWaiting = new AtomicBoolean();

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
        refreshWaiting.set(false);
        setShown(card, available);
        grid.getChildren().clear();
        showMessage(messageLabel, null, false);
        refresh();
    }

    /** Tells if the user sees the pins. */
    void setOpen(boolean nowOpen) {
        open = nowOpen;
        refresh();
    }

    @FXML
    private void refresh() {
        if (available && open && refreshWaiting.compareAndSet(false, true)) {
            runAndShowPins(api -> {
                refreshWaiting.set(false); // a change that comes from now on needs another refresh
                return null;
            });
        }
    }

    private void runAndShowPins(Command<Void> command) {
        showResult(session.run(api -> {
            command.run(api);
            return GpioPin.readAll(api);
        }), this::showPins, messageLabel, "The command failed");
    }

    private void showPins(List<GpioPin> pins) {
        showMessage(messageLabel, null, false);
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
