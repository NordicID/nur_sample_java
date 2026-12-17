package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.AccSensorRangeData;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.sampleapp.accessory.DistanceLimits;
import com.nordicid.sampleapp.accessory.DistanceService;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.inventory.Starter;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableStringValue;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static com.nordicid.sampleapp.ui.Nodes.addColumn;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.setUpSpinner;
import static com.nordicid.sampleapp.ui.Nodes.showBadge;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;

/**
 * The distance pane: shows the distance, and what happens when an object comes near.
 *
 * <p>The sensor is in use while this pane is open. If an action has been chosen, it stays in use after that.
 */
public class DistanceController {
    /** The longest distance that the sensor can measure. It reports a longer one if it sees nothing. */
    private static final int MAX_MM = 2000;
    private static final int CHART_SECONDS = 30;
    private static final double REFRESH_SECONDS = 0.2;
    private static final int MAX_DETECTIONS = 100;
    private static final int BEEP_MS = 100;

    /** What an object starts when it is detected. */
    private enum Action {
        NOTHING("Do nothing"),
        RUN_INVENTORY("Start inventory"),
        SINGLE_INVENTORY("Single inventory"),
        BEEP("Beep");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** @param distance the distance in words, or an empty text if measuring it failed */
    record Detection(long time, boolean detected, String distance) {
    }

    @FXML
    private Button onceButton;
    @FXML
    private Button startButton;
    @FXML
    private Button stopButton;
    @FXML
    private Label stateBadge;
    @FXML
    private Label distanceLabel;
    @FXML
    private LineChart<Number, Number> chart;
    @FXML
    private NumberAxis timeAxis;
    @FXML
    private NumberAxis distanceAxis;
    @FXML
    private TableView<Detection> table;
    @FXML
    private Spinner<Integer> nearSpinner;
    @FXML
    private Spinner<Integer> goneSpinner;
    @FXML
    private Label limitsMessage;
    @FXML
    private ComboBox<Action> actionBox;

    private final XYChart.Series<Number, Number> nearLine = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> goneLine = new XYChart.Series<>();
    private final Timeline refreshTimer =
            new Timeline(new KeyFrame(Duration.seconds(REFRESH_SECONDS), event -> refresh()));
    /** The distances in the chart, with null where the sensor has seen nothing. */
    private final List<Integer> distances = new ArrayList<>();

    /** A reader with a distance sensor is connected. */
    private final BooleanProperty connected = new SimpleBooleanProperty();

    private ReaderSession session;
    private InventoryService inventory;
    private DistanceService service;
    private DistanceLimits limits = new DistanceLimits(400, 600);
    /** The newest distance from the reader. The events set it on another thread, more often than it is shown. */
    private volatile int newestDistance;
    private boolean open;
    private boolean streaming;

    @FXML
    private void initialize() {
        refreshTimer.setCycleCount(Animation.INDEFINITE);
        setUpSpinner(nearSpinner, 0, MAX_MM, 10);
        setUpSpinner(goneSpinner, 0, MAX_MM, 10);
        nearSpinner.getValueFactory().setValue(limits.nearMm());
        goneSpinner.getValueFactory().setValue(limits.goneMm());
        actionBox.getItems().setAll(Action.values());
        actionBox.setValue(Action.NOTHING);

        timeAxis.setUpperBound(CHART_SECONDS);
        distanceAxis.setUpperBound(MAX_MM);
        chart.getData().addAll(List.of(nearLine, goneLine));
        showLimits();

        addColumn(table, "Time", 130, detection -> Nodes.formatTime(detection.time()));
        addColumn(table, "Event", 180, detection -> detection.detected() ? "Object detected" : "Object gone");
        addColumn(table, "Distance", 130, Detection::distance);
        showStreaming(false);
    }

    void start(ReaderSession readerSession, InventoryService inventoryService) {
        session = readerSession;
        inventory = inventoryService;
        service = new DistanceService(session);
        actionBox.setOnAction(event -> changeAction());
        session.addEventListener(new ReaderEvents() {
            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                if (DistanceService.isDistanceEvent(event)) {
                    boolean detected = event.direction == 1;
                    Platform.runLater(() -> handle(detected));
                }
            }

            @Override
            public void onRangeData(AccSensorRangeData event) {
                newestDistance = event.range;
            }
        });
    }

    /** What the sensor does while other panes are open, in words for the user, or an empty text. */
    ObservableStringValue backgroundUse() {
        return Bindings.createStringBinding(() -> {
            Action action = actionBox.getValue();
            boolean inUse = connected.get() && (action == Action.RUN_INVENTORY || action == Action.SINGLE_INVENTORY);
            return inUse ? "The distance sensor controls the inventory." : "";
        }, connected, actionBox.valueProperty());
    }

    void show(ReaderStatus status) {
        connected.set(status.isConnected() && status.details().accessories().distanceSensor());
        if (connected.get()) {
            useSensor();
        } else {
            showStreaming(false);
            showDetected(null);
        }
    }

    /** Tells if the user sees this pane. */
    void setOpen(boolean nowOpen) {
        if (open != nowOpen) {
            open = nowOpen;
            showStreaming(false);
            useSensor();
        }
    }

    private void changeAction() {
        if (connected.get() && actionBox.getValue() != Action.RUN_INVENTORY) {
            inventory.stop(Starter.SENSOR); // nothing else would end it when the object is gone
        }
        useSensor();
    }

    /** Writes to the reader what the sensor has to do now. */
    private void useSensor() {
        if (!connected.get()) {
            return;
        }
        DistanceLimits used = limits;
        CompletableFuture<Void> change = open || actionBox.getValue() != Action.NOTHING
                ? service.detect(used, streaming) : service.release();
        change.whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                showMessage(limitsMessage, "In use: %d and %d mm.".formatted(used.nearMm(), used.goneMm()), false);
            } else {
                showStreaming(false);
                showMessage(limitsMessage, "The sensor did not accept the settings: " + failure.getMessage(), true);
            }
        }));
    }

    @FXML
    private void applyLimits() {
        try {
            limits = new DistanceLimits(nearSpinner.getValue(), goneSpinner.getValue());
        } catch (IllegalArgumentException e) {
            showMessage(limitsMessage, e.getMessage(), true);
            return;
        }
        showLimits();
        useSensor();
    }

    private void showLimits() {
        showLimit(nearLine, limits.nearMm());
        showLimit(goneLine, limits.goneMm());
    }

    private static void showLimit(XYChart.Series<Number, Number> line, int distance) {
        line.getData().setAll(List.of(new XYChart.Data<>(0, distance), new XYChart.Data<>(CHART_SECONDS, distance)));
    }

    @FXML
    private void measureOnce() {
        service.measure().whenComplete((distance, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                showDistance(distance);
            } else {
                distanceLabel.setText("Measuring failed: " + failure.getMessage());
            }
        }));
    }

    @FXML
    private void startStreaming() {
        distances.clear();
        newestDistance = 0;
        showStreaming(true);
        useSensor();
    }

    @FXML
    private void stopStreaming() {
        showStreaming(false);
        useSensor();
    }

    private void showStreaming(boolean nowStreaming) {
        streaming = nowStreaming;
        onceButton.setDisable(streaming);
        setShown(startButton, !streaming);
        setShown(stopButton, streaming);
        if (streaming) {
            refreshTimer.play();
        } else {
            refreshTimer.stop();
        }
    }

    private void refresh() {
        int distance = newestDistance;
        showDistance(distance);
        distances.add(isInRange(distance) ? distance : null);
        if (distances.size() > CHART_SECONDS / REFRESH_SECONDS) {
            distances.remove(0);
        }
        var lines = chart.getData();
        lines.remove(2, lines.size()); // all but the two limits
        lines.addAll(ChartLines.of(distances, REFRESH_SECONDS));
    }

    private void showDistance(int distance) {
        distanceLabel.setText(describe(distance));
    }

    private static String describe(int distance) {
        return isInRange(distance) ? distance + " mm" : "Out of range";
    }

    private static boolean isInRange(int distance) {
        return distance > 0 && distance <= MAX_MM;
    }

    private void handle(boolean detected) {
        long now = System.currentTimeMillis();
        showDetected(detected);
        switch (actionBox.getValue()) {
            case RUN_INVENTORY -> {
                if (detected) {
                    inventory.start(Starter.SENSOR);
                } else {
                    inventory.stop(Starter.SENSOR);
                }
            }
            case SINGLE_INVENTORY -> {
                if (detected) {
                    inventory.runOnce(Starter.SENSOR);
                }
            }
            case BEEP -> {
                if (detected) {
                    beep();
                }
            }
            case NOTHING -> { }
        }
        // Last, so that the action does not have to wait for it.
        service.measure().whenComplete((distance, failure) -> Platform.runLater(() ->
                addDetection(new Detection(now, detected, failure == null ? describe(distance) : ""))));
    }

    private void beep() {
        session.runAccessory(accessories -> {
            accessories.beepAsync(BEEP_MS);
            return null;
        }); // it can fail only if the connection is lost, which the sidebar tells
    }

    private void addDetection(Detection detection) {
        table.getItems().add(0, detection);
        if (table.getItems().size() > MAX_DETECTIONS) {
            table.getItems().remove(MAX_DETECTIONS);
        }
    }

    /** @param detected null if it is not known */
    private void showDetected(Boolean detected) {
        setShown(stateBadge, detected != null);
        boolean near = Boolean.TRUE.equals(detected);
        showBadge(stateBadge, near ? "Object detected" : "No object", near ? "badge-success" : "badge-secondary");
    }

    @FXML
    private void clear() {
        table.getItems().clear();
    }
}
