package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.nurapi.NurRespScanChannelInfo;
import com.nordicid.sampleapp.diagnostics.AntennaTest;
import com.nordicid.sampleapp.diagnostics.AntennaTest.Measurement;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.reader.ReaderSession;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;

/** Measures the antennas, and the signals of other devices on the channels of the region. */
public class RadioTestController {
    @FXML
    private Button antennaStartButton;
    @FXML
    private Button antennaStopButton;
    @FXML
    private Label antennaMessage;
    @FXML
    private LineChart<Number, Number> antennaChart;
    @FXML
    private Node channelCard;
    @FXML
    private Button channelButton;
    @FXML
    private Label channelMessage;
    @FXML
    private LineChart<Number, Number> channelChart;

    private ReaderSession session;
    private InventoryService inventory;
    private AntennaTest antennaTest;
    private boolean inventoryRunning;
    private boolean testRunning;

    @FXML
    private void initialize() {
        setShown(antennaStopButton, false);
    }

    void start(ReaderSession readerSession, InventoryService inventoryService) {
        session = readerSession;
        inventory = inventoryService;
        antennaTest = new AntennaTest(session);
        inventory.addStatusListener(status -> Platform.runLater(() -> {
            inventoryRunning = status.running();
            enableButtons();
        }));
    }

    /** Removes the results of an earlier reader. */
    void clear() {
        setShown(channelCard, false);
        for (LineChart<Number, Number> chart : List.of(antennaChart, channelChart)) {
            chart.getData().clear();
            setShown(chart, false);
        }
        showMessage(antennaMessage, null, false);
        showMessage(channelMessage, null, false);
    }

    void show(NurRespDevCaps capabilities) {
        setShown(channelCard, capabilities.canScanChannels());
    }

    private void enableButtons() {
        antennaStartButton.setDisable(inventoryRunning || testRunning);
        channelButton.setDisable(inventoryRunning || testRunning);
    }

    @FXML
    private void testAntennas() {
        antennaChart.getData().clear();
        setShown(antennaChart, true);
        showMessage(antennaMessage, "Measuring…", false);
        setShown(antennaStopButton, true);
        runTest(() -> antennaTest.start(measurement -> Platform.runLater(() -> add(measurement))))
                .whenComplete((completed, failure) -> Platform.runLater(() -> {
            setShown(antennaStopButton, false);
            if (failure == null) {
                showMessage(antennaMessage, completed ? "Done." : "Stopped.", false);
            } else {
                showMessage(antennaMessage, "The test failed: " + failure.getMessage(), true);
            }
        }));
    }

    /** Each antenna has a line of its own. */
    private void add(Measurement measurement) {
        var lines = antennaChart.getData();
        if (lines.isEmpty() || !lines.get(lines.size() - 1).getName().equals(measurement.antenna())) {
            XYChart.Series<Number, Number> line = new XYChart.Series<>();
            line.setName(measurement.antenna());
            lines.add(line);
        }
        lines.get(lines.size() - 1).getData()
                .add(new XYChart.Data<>(measurement.frequencyMhz(), measurement.powerDbm()));
    }

    @FXML
    private void stopAntennaTest() {
        antennaTest.stop();
    }

    @FXML
    private void scanChannels() {
        showMessage(channelMessage, "Scanning…", false);
        runTest(() -> session.run(NurApi::scanChannels)).whenComplete((channels, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                show(channels);
            } else {
                showMessage(channelMessage, "The scan failed: " + failure.getMessage(), true);
            }
        }));
    }

    private void show(NurRespScanChannelInfo[] channels) {
        XYChart.Series<Number, Number> line = new XYChart.Series<>();
        for (NurRespScanChannelInfo channel : channels) {
            line.getData().add(new XYChart.Data<>(channel.freq / 1000.0, channel.rssi));
        }
        channelChart.getData().clear();
        channelChart.getData().add(line);
        setShown(channelChart, true);
        Arrays.stream(channels).max(Comparator.comparingInt(channel -> channel.rssi)).ifPresent(strongest ->
                showMessage(channelMessage, String.format(Locale.ROOT, "The strongest signal is %d dBm on %.3f MHz.",
                        strongest.rssi, strongest.freq / 1000.0), false));
    }

    /** The trigger and the distance sensor must not start an inventory during a test. */
    private <T> CompletableFuture<T> runTest(Supplier<CompletableFuture<T>> test) {
        testRunning = true;
        enableButtons();
        inventory.pause();
        CompletableFuture<T> result = test.get();
        result.whenComplete((value, failure) -> Platform.runLater(() -> {
            inventory.resume();
            testRunning = false;
            enableButtons();
        }));
        return result;
    }
}
