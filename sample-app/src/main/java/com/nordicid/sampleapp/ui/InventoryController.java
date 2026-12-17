package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApi;
import com.nordicid.sampleapp.inventory.InventoryModel;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.inventory.InventorySetup;
import com.nordicid.sampleapp.inventory.InventorySnapshot;
import com.nordicid.sampleapp.inventory.InventorySnapshot.Statistics;
import com.nordicid.sampleapp.inventory.InventoryStatus;
import com.nordicid.sampleapp.inventory.Starter;
import com.nordicid.sampleapp.inventory.TagRecord;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.GridPane;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static com.nordicid.sampleapp.ui.Nodes.addRow;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showText;

/** The inventory pane: runs the inventory, and shows the tags and the statistics. */
public class InventoryController {
    /** Fast enough to look immediate, and slow enough for thousands of tags. */
    private static final Duration REFRESH_INTERVAL = Duration.millis(200);
    private static final int CHART_SECONDS = 60;

    /** The controls that need a reader. */
    @FXML
    private Node readerPane;
    @FXML
    private SettingsController settingsController;
    @FXML
    private Node setupControls;
    @FXML
    private ComboBox<Choice> qBox;
    @FXML
    private ComboBox<Choice> sessionBox;
    @FXML
    private ComboBox<Choice> roundsBox;
    @FXML
    private ComboBox<Choice> targetBox;
    @FXML
    private Button onceButton;
    @FXML
    private Button startButton;
    @FXML
    private Button stopButton;
    @FXML
    private Button inspectButton;
    @FXML
    private Label problemLabel;
    @FXML
    private Label summaryLabel;
    @FXML
    private ToggleButton chartButton;
    @FXML
    private LineChart<Number, Number> chart;
    @FXML
    private NumberAxis timeAxis;
    @FXML
    private TableView<TagRow> table;
    @FXML
    private Label emptyLabel;
    @FXML
    private GridPane statisticsGrid;

    private final XYChart.Series<Number, Number> speedSeries = new XYChart.Series<>();
    private final Timeline refreshTimer = new Timeline(new KeyFrame(REFRESH_INTERVAL, event -> refresh()));

    private Label currentSpeed;
    private Label averageSpeed;
    private Label topSpeed;
    private Label tagCount;
    private Label allFoundIn;
    private Label elapsed;
    private Label rounds;
    private Label reads;

    private TagTable tagTable;
    private ReaderSession session;
    private InventoryModel model;
    private InventoryService service;
    /** The boxes show the values of the reader. */
    private boolean setupShown;
    private boolean inventoryRunning;

    @FXML
    private void initialize() {
        refreshTimer.setCycleCount(Animation.INDEFINITE);
        tagTable = new TagTable(table, this::inspect);
        inspectButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull()
                .or(readerPane.disabledProperty()));

        qBox.getItems().setAll(numbers(15));
        sessionBox.getItems().setAll(List.of(new Choice(0, "0"), new Choice(1, "1"), new Choice(2, "2"),
                new Choice(3, "3")));
        roundsBox.getItems().setAll(numbers(10));
        targetBox.getItems().setAll(List.of(new Choice(NurApi.INVTARGET_A, "A"), new Choice(NurApi.INVTARGET_B, "B"),
                new Choice(NurApi.INVTARGET_AB, "A and B")));
        for (ComboBox<Choice> box : List.of(qBox, sessionBox, roundsBox, targetBox)) {
            box.setOnAction(event -> writeSetup());
        }

        currentSpeed = addRow(statisticsGrid, "Tags per second", "");
        averageSpeed = addRow(statisticsGrid, "Average", "");
        topSpeed = addRow(statisticsGrid, "Top", "");
        tagCount = addRow(statisticsGrid, "Tags found", "");
        allFoundIn = addRow(statisticsGrid, "All found in", "");
        elapsed = addRow(statisticsGrid, "Inventory time", "");
        rounds = addRow(statisticsGrid, "Rounds", "");
        reads = addRow(statisticsGrid, "Total reads", "");

        chart.getData().add(speedSeries);
        setShown(chart, false);
    }

    /** For the reader, 0 means that it selects the value itself. */
    private static List<Choice> numbers(int highest) {
        return IntStream.rangeClosed(0, highest)
                .mapToObj(value -> new Choice(value, value == 0 ? "Auto" : String.valueOf(value))).toList();
    }

    void start(ReaderSession readerSession, InventoryModel inventoryModel, InventoryService inventoryService) {
        session = readerSession;
        model = inventoryModel;
        service = inventoryService;
        service.addStatusListener(status -> Platform.runLater(() -> show(status)));
        settingsController.start(session, service, this::loadSettings);
        show(new InventoryStatus(false, null));
    }

    private void loadSettings() {
        readSetup();
        settingsController.load();
    }

    void show(ReaderStatus status) {
        readerPane.setDisable(!status.isConnected());
        // While an inventory runs, the reader does not tell that the antenna is missing. A single one fails with it.
        emptyLabel.setText(status.isConnected() ? "No tags have been read. If there are tags near the reader, select"
                + " Single to see if the antenna has a problem." : "Connect a reader to read tags.");
        if (status.isConnected()) {
            loadSettings();
        }
    }

    private void show(InventoryStatus status) {
        showText(problemLabel, status.problem());
        inventoryRunning = status.running();
        enableSetup();
        onceButton.setDisable(status.running());
        setShown(startButton, !status.running());
        setShown(stopButton, status.running());
        if (status.running()) {
            speedSeries.getData().clear();
            refreshTimer.play();
        } else {
            refreshTimer.stop();
        }
        refresh();
    }

    private void refresh() {
        InventorySnapshot snapshot = model.snapshot(System.currentTimeMillis());
        tagTable.show(snapshot.tags());

        Statistics statistics = snapshot.statistics();
        summaryLabel.setText("Last result: %d tags   Collisions: %d   Q: %d".formatted(
                statistics.tagsInLastResult(), statistics.collisions(), statistics.q()));
        currentSpeed.setText(wholeNumber(statistics.tagsPerSecond()));
        averageSpeed.setText(wholeNumber(statistics.averageTagsPerSecond()));
        topSpeed.setText(wholeNumber(statistics.topTagsPerSecond()));
        tagCount.setText(String.valueOf(snapshot.tags().size()));
        allFoundIn.setText(seconds(statistics.allFoundInMs()));
        elapsed.setText(seconds(statistics.elapsedMs()));
        rounds.setText(String.valueOf(statistics.rounds()));
        reads.setText(String.valueOf(statistics.reads()));
        addToChart(statistics);
    }

    private void addToChart(Statistics statistics) {
        double time = statistics.elapsedMs() / 1000.0;
        var points = speedSeries.getData();
        points.add(new XYChart.Data<>(time, statistics.tagsPerSecond()));
        double oldest = Math.max(0, time - CHART_SECONDS);
        points.removeIf(point -> point.getXValue().doubleValue() < oldest);
        timeAxis.setLowerBound(oldest);
        timeAxis.setUpperBound(oldest + CHART_SECONDS);
    }

    private static String wholeNumber(double value) {
        return String.valueOf(Math.round(value));
    }

    private static String seconds(long milliseconds) {
        return String.format(Locale.ROOT, "%.1f s", milliseconds / 1000.0);
    }

    /** Until the values have been read, they cannot be changed. */
    private void readSetup() {
        setupShown = false;
        enableSetup();
        session.run(InventorySetup::read).thenAccept(setup -> Platform.runLater(() -> showSetup(setup)));
    }

    private void showSetup(InventorySetup setup) {
        Choice.select(qBox, setup.q());
        Choice.select(sessionBox, setup.session());
        Choice.select(roundsBox, setup.rounds());
        Choice.select(targetBox, setup.target());
        setupShown = true;
        enableSetup();
    }

    private void enableSetup() {
        setupControls.setDisable(!setupShown || inventoryRunning);
    }

    private void writeSetup() {
        if (!setupShown) {
            return; // the program has changed the box, not the user
        }
        InventorySetup setup = new InventorySetup(qBox.getValue().value(), sessionBox.getValue().value(),
                roundsBox.getValue().value(), targetBox.getValue().value());
        session.run(api -> {
            setup.write(api);
            return null;
        }).whenComplete((result, failure) -> Platform.runLater(() -> showText(problemLabel,
                failure == null ? null : "Changing the setting failed: " + failure.getMessage())));
        readSetup();
    }

    @FXML
    private void runOnce() {
        service.runOnce(Starter.USER);
    }

    @FXML
    private void start() {
        service.start(Starter.USER);
    }

    @FXML
    private void stop() {
        service.stop();
    }

    @FXML
    private void clear() {
        model.clear(System.currentTimeMillis());
        speedSeries.getData().clear();
        refresh();
    }

    @FXML
    private void inspectSelected() {
        inspect(tagTable.selectedTag());
    }

    private void inspect(TagRecord tag) {
        if (readerPane.isDisabled()) {
            return; // a double click on a tag that was found before the reader was disconnected
        }
        // The commands for the tag would have to share the radio with the inventory.
        service.pause();
        TagController.open(table, session, tag, model::remove);
        service.resume();
        refresh();
    }

    @FXML
    private void showChart() {
        setShown(chart, chartButton.isSelected());
        chartButton.setText(chartButton.isSelected() ? "Hide chart" : "Show chart");
    }
}
