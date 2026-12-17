package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.AccBattery;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.sampleapp.diagnostics.DeviceInfo;
import com.nordicid.sampleapp.diagnostics.HealthReport;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.reader.ReaderDetails;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.util.Duration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;
import static com.nordicid.sampleapp.ui.Nodes.showRows;

/**
 * The diagnostics pane: the condition of the reader, and commands that help to find out what is wrong.
 *
 * <p>It reads values from the reader only while it is open.
 */
public class DiagnosticsController {
    private static final Duration REFRESH_INTERVAL = Duration.seconds(5);
    private static final int BEEP_MS = 200;
    private static final int VIBRATION_MS = 200;

    @FXML
    private Label offlineLabel;
    @FXML
    private Node content;
    @FXML
    private Button beepButton;
    @FXML
    private Button vibrateButton;
    @FXML
    private Button powerOffButton;
    @FXML
    private Label actionMessage;
    @FXML
    private Node healthCard;
    @FXML
    private GridPane healthGrid;
    @FXML
    private Node batteryCard;
    @FXML
    private GridPane batteryGrid;
    @FXML
    private GridPane deviceGrid;
    /** The names of these are the {@code fx:id} of the included part and "Controller". */
    @FXML
    private KeyboardModeController keyboardModeController;
    @FXML
    private GpioController gpioController;
    @FXML
    private RadioTestController radioTestController;

    private final Timeline refreshTimer = new Timeline(new KeyFrame(REFRESH_INTERVAL, event -> refresh()));
    private ReaderSession session;
    private boolean open;
    /** The connected reader, or null. */
    private ReaderDetails reader;
    /** What the RFID module of the connected reader can do, or null until it has been read. */
    private NurRespDevCaps capabilities;

    @FXML
    private void initialize() {
        refreshTimer.setCycleCount(Animation.INDEFINITE);
    }

    void start(ReaderSession readerSession, InventoryService inventory) {
        session = readerSession;
        keyboardModeController.start(session);
        gpioController.start(session);
        radioTestController.start(session, inventory);
    }

    void show(ReaderStatus status) {
        reader = status.details();
        capabilities = null;
        setShown(offlineLabel, !status.isConnected());
        setShown(content, status.isConnected());
        if (status.isConnected()) {
            boolean handheld = reader.accessories().supported();
            showMessage(actionMessage, null, false);
            setShown(beepButton, handheld);
            setShown(vibrateButton, reader.accessories().vibrator());
            setShown(powerOffButton, handheld);
            setShown(batteryCard, handheld);
            setShown(healthCard, false);
            keyboardModeController.show(reader.accessories());
            gpioController.show(reader);
            radioTestController.clear();
        }
        update();
    }

    /** Tells if the user sees this pane. */
    void setOpen(boolean nowOpen) {
        open = nowOpen;
        update();
    }

    private void update() {
        if (!open || reader == null) {
            refreshTimer.stop();
        } else if (capabilities == null) {
            load();
        } else {
            refresh();
            refreshTimer.playFromStart();
        }
    }

    /** Reads what does not change while the reader is connected. */
    private void load() {
        ReaderDetails loading = reader;
        session.run(api -> api.getDeviceCaps()).thenAccept(result -> Platform.runLater(() -> {
            if (reader == loading && capabilities == null) {
                capabilities = result;
                setShown(beepButton, loading.accessories().supported() || result.canBeep());
                setShown(healthCard, result.hasDiagnostics());
                radioTestController.show(result);
                update();
            }
        }));
        if (loading.accessories().supported()) {
            keyboardModeController.load();
            showWhenRead(deviceGrid, session.runAccessory(DeviceInfo::readHandheld)
                    .thenCombine(session.run(DeviceInfo::readModule), (handheld, module) -> {
                        Map<String, String> all = new LinkedHashMap<>(handheld);
                        all.putAll(module);
                        return all;
                    }));
        } else {
            showWhenRead(deviceGrid, session.run(DeviceInfo::readModule));
        }
        gpioController.refresh();
    }

    /** Reads what changes all the time. */
    private void refresh() {
        if (capabilities.hasDiagnostics()) {
            showWhenRead(healthGrid, session.run(HealthReport::read));
        }
        if (reader.accessories().supported()) {
            showWhenRead(batteryGrid, session.runAccessory(accessories -> describe(accessories.getBatteryInfo())));
        }
    }

    private static Map<String, String> describe(AccBattery battery) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("Charge", ReaderDetails.describe(battery));
        values.put("Voltage", battery.voltage < 0 ? "Not available" : battery.voltage + " mV");
        return values;
    }

    /** If reading fails, the earlier values stay. The session notices by itself if the reader does not answer. */
    private static void showWhenRead(GridPane grid, CompletableFuture<Map<String, String>> values) {
        values.thenAccept(rows -> Platform.runLater(() -> showRows(grid, rows)));
    }

    @FXML
    private void ping() {
        report(session.run(api -> {
            long start = System.nanoTime();
            api.ping();
            return "The reader answered in " + (System.nanoTime() - start) / 1_000_000 + " ms.";
        }));
    }

    @FXML
    private void beep() {
        boolean handheld = reader.accessories().supported();
        report(handheld ? session.runAccessory(accessories -> {
            accessories.beepAsync(BEEP_MS);
            return "Beep sent.";
        }) : session.run(api -> {
            api.beep();
            return "Beep sent.";
        }));
    }

    @FXML
    private void vibrate() {
        report(session.runAccessory(accessories -> {
            accessories.vibrate(VIBRATION_MS);
            return "Vibration sent.";
        }));
    }

    @FXML
    private void restart() {
        if (!Dialogs.confirm(content, "Restart", "The connection ends while the reader restarts. Settings that are"
                + " not stored in the reader are lost.", "Restart")) {
            return;
        }
        boolean handheld = reader.accessories().supported();
        report(handheld ? session.runAccessory(accessories -> {
            accessories.restartBLEModule(); // in spite of the name, this restarts the whole reader
            return "The reader restarts.";
        }) : session.run(api -> {
            api.moduleRestart();
            return "The reader restarts.";
        }));
    }

    @FXML
    private void powerOff() {
        if (Dialogs.confirm(content, "Power off", "The connection ends. Switch the reader on with its trigger when"
                + " you need it again.", "Power off")) {
            report(session.runAccessory(accessories -> {
                // Runs after this command, so that the session does not try to connect again. Call it first, because
                // the reader can be off before it has answered, and then powerDown() fails.
                session.disconnect();
                accessories.powerDown();
                return "The reader switches itself off.";
            }));
        }
    }

    /** Shows the result of a command, or why it failed. */
    private void report(CompletableFuture<String> command) {
        command.whenComplete((message, failure) -> Platform.runLater(() -> showMessage(actionMessage,
                failure == null ? message : "The command failed: " + failure.getMessage(), failure != null)));
    }
}
