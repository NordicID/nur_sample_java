package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.AccBattery;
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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;
import static com.nordicid.sampleapp.ui.Nodes.showResult;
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
    /** The values that do not change have been read from the connected reader. */
    private boolean loaded;
    private CompletableFuture<?> lastRefresh = CompletableFuture.completedFuture(null);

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
        loaded = false;
        setShown(offlineLabel, !status.isConnected());
        setShown(content, status.isConnected());
        if (status.isConnected()) {
            boolean handheld = reader.accessories().supported();
            showMessage(actionMessage, null, false);
            List.of(healthGrid, deviceGrid, batteryGrid).forEach(grid -> grid.getChildren().clear());
            setShown(beepButton, handheld || reader.capabilities().canBeep());
            setShown(vibrateButton, reader.accessories().vibrator());
            setShown(powerOffButton, handheld);
            setShown(batteryCard, handheld);
            setShown(healthCard, reader.capabilities().hasDiagnostics());
            keyboardModeController.show(reader.accessories());
            gpioController.show(reader);
            radioTestController.show(reader.capabilities());
        }
        update();
    }

    /** Tells if the user sees this pane. */
    void setOpen(boolean nowOpen) {
        open = nowOpen;
        gpioController.setOpen(open);
        if (!open) {
            radioTestController.stopAntennaTest();
        }
        update();
    }

    private void update() {
        if (!open || reader == null) {
            refreshTimer.stop();
            return;
        }
        if (!loaded) {
            loaded = true;
            load();
        }
        refresh();
        refreshTimer.playFromStart();
    }

    /** Reads what does not change while the reader is connected. */
    private void load() {
        if (reader.accessories().supported()) {
            keyboardModeController.load();
            showWhenRead(deviceGrid, session.runAccessory(DeviceInfo::readHandheld)
                    .exceptionally(failure -> Map.of()) // the values of the module are still useful
                    .thenCombine(session.run(DeviceInfo::readModule), (handheld, module) -> {
                        Map<String, String> all = new LinkedHashMap<>(handheld);
                        all.putAll(module);
                        return all;
                    }));
        } else {
            showWhenRead(deviceGrid, session.run(DeviceInfo::readModule));
        }
    }

    /** Reads what changes all the time. During a long command, such as the antenna test, the last one still waits. */
    private void refresh() {
        if (!lastRefresh.isDone()) {
            return;
        }
        if (reader.capabilities().hasDiagnostics()) {
            lastRefresh = showWhenRead(healthGrid, session.run(HealthReport::read));
        }
        if (reader.accessories().supported()) {
            lastRefresh = showWhenRead(batteryGrid,
                    session.runAccessory(accessories -> describe(accessories.getBatteryInfo())));
        }
    }

    private static Map<String, String> describe(AccBattery battery) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("Charge", ReaderDetails.describe(battery));
        values.put("Voltage", battery.voltage < 0 ? "Not available" : battery.voltage + " mV");
        return values;
    }

    /** If reading fails, the earlier values stay. The session notices by itself if the reader does not answer. */
    private static CompletableFuture<Void> showWhenRead(GridPane grid, CompletableFuture<Map<String, String>> values) {
        return values.thenAccept(rows -> Platform.runLater(() -> showRows(grid, rows)));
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
        boolean handheld = reader.accessories().supported(); // the connection can end during the question
        if (!Dialogs.confirm(content, "Restart", "The connection ends while the reader restarts. Settings that are"
                + " not stored in the reader are lost.", "Restart")) {
            return;
        }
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
        showResult(command, message -> showMessage(actionMessage, message, false), actionMessage,
                "The command failed");
    }
}
