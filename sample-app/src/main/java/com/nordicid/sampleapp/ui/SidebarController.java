package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.reader.ReaderAddress;
import com.nordicid.sampleapp.reader.ReaderDetails;
import com.nordicid.sampleapp.reader.ReaderDetails.Accessories;
import com.nordicid.sampleapp.reader.ReaderDiscovery;
import com.nordicid.sampleapp.reader.ReaderDiscovery.FoundReader;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import com.nordicid.sampleapp.reader.ReaderStatus.State;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.List;
import java.util.Objects;

import static com.nordicid.sampleapp.ui.Nodes.addRow;
import static com.nordicid.sampleapp.ui.Nodes.helpLabel;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showText;

/** The sidebar: finds and connects a reader, and shows what the connected reader is and has. */
public class SidebarController {
    private static final Duration BATTERY_INTERVAL = Duration.seconds(30);

    @FXML
    private Label stateLabel;
    @FXML
    private Label addressLabel;
    @FXML
    private Label problemLabel;
    @FXML
    private VBox connectPane;
    @FXML
    private TextField addressField;
    @FXML
    private CheckBox reconnectBox;
    @FXML
    private Button disconnectButton;
    @FXML
    private VBox foundCard;
    @FXML
    private Button searchButton;
    @FXML
    private VBox foundList;
    @FXML
    private VBox readerCard;
    @FXML
    private GridPane readerGrid;
    @FXML
    private VBox accessoriesCard;
    @FXML
    private GridPane accessoriesGrid;

    private final Timeline batteryTimer = new Timeline(new KeyFrame(BATTERY_INTERVAL, event -> refreshBattery()));
    private Label batteryLabel;
    private ReaderSession session;
    private int runningSearches;

    void start(ReaderSession readerSession) {
        session = readerSession;
        batteryTimer.setCycleCount(Animation.INDEFINITE);
        search();
    }

    void show(ReaderStatus status) {
        boolean disconnected = status.state() == State.DISCONNECTED;
        stateLabel.setText(status.state().label());
        showText(addressLabel, disconnected ? null : status.address().text());
        showText(problemLabel, status.problem());

        setShown(connectPane, disconnected);
        setShown(foundCard, disconnected);
        setShown(disconnectButton, !disconnected);
        disconnectButton.setDisable(false);
        setShown(readerCard, status.isConnected());
        setShown(accessoriesCard, status.isConnected());
        batteryTimer.stop();
        if (status.isConnected()) {
            showDetails(status.details());
        }
    }

    private void showDetails(ReaderDetails details) {
        readerGrid.getChildren().clear();
        addRow(readerGrid, "Name", details.name());
        addRow(readerGrid, "Module serial", details.serial());
        addRow(readerGrid, "Firmware", details.firmware());
        addRow(readerGrid, "Module", details.module());
        addRow(readerGrid, "Antennas", String.valueOf(details.antennaCount()));
        addRow(readerGrid, "GPIO", String.valueOf(details.gpioCount()));

        accessoriesGrid.getChildren().clear();
        Accessories accessories = details.accessories();
        if (accessories.supported()) {
            addRow(accessoriesGrid, "Barcode reader", availability(accessories.barcodeReader()));
            addRow(accessoriesGrid, "Distance sensor", availability(accessories.distanceSensor()));
            addRow(accessoriesGrid, "Vibrator", availability(accessories.vibrator()));
            batteryLabel = addRow(accessoriesGrid, "Battery", accessories.battery());
            batteryTimer.play();
        } else {
            accessoriesGrid.add(helpLabel("This reader has no accessories."), 0, 0);
        }
    }

    private void refreshBattery() {
        session.runAccessory(accessories -> ReaderDetails.describe(accessories.getBatteryInfo()))
                .thenAccept(battery -> Platform.runLater(() -> batteryLabel.setText(battery)));
    }

    private static String availability(boolean available) {
        return available ? "Available" : "Not available";
    }

    @FXML
    private void connectToAddress() {
        try {
            session.connect(ReaderAddress.parse(addressField.getText()));
        } catch (IllegalArgumentException e) {
            showText(problemLabel, e.getMessage());
        }
    }

    /** An attempt to connect cannot be interrupted, so disconnecting can take some seconds. */
    @FXML
    private void disconnect() {
        stateLabel.setText("Disconnecting…");
        disconnectButton.setDisable(true);
        session.disconnect();
    }

    @FXML
    private void setAutoReconnect() {
        session.setAutoReconnect(reconnectBox.isSelected());
    }

    /** Starts one search for each kind of connection, and shows the readers of each one when it ends. */
    @FXML
    private void search() {
        foundList.getChildren().clear();
        var kinds = ReaderDiscovery.availableKinds();
        setRunningSearches(kinds.size());
        for (ReaderAddress.Kind kind : kinds) {
            ReaderDiscovery.search(kind).whenComplete((readers, failure) -> Platform.runLater(() -> {
                if (failure == null) {
                    addFound(readers);
                } else {
                    foundList.getChildren().add(helpLabel(
                            kind.label() + ": searching failed. " + Objects.toString(failure.getMessage(), "")));
                }
                setRunningSearches(runningSearches - 1);
            }));
        }
    }

    private void setRunningSearches(int count) {
        runningSearches = count;
        searchButton.setDisable(count > 0);
        searchButton.setText(count > 0 ? "Searching…" : "Search");
        if (count == 0 && foundList.getChildren().isEmpty()) {
            foundList.getChildren().add(helpLabel(
                    "No readers found. Check that the reader is on, or type its address."));
        }
    }

    private void addFound(List<FoundReader> readers) {
        for (FoundReader reader : readers) {
            foundList.getChildren().add(foundRow(reader));
        }
    }

    private Node foundRow(FoundReader reader) {
        boolean connectable = reader.address() != null;
        VBox texts = new VBox(new Label(reader.name()), helpLabel(
                connectable ? reader.address().text() : "In client mode. It does not accept connections."));
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox row = new HBox(8, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        if (connectable) {
            Button connect = new Button("Connect");
            connect.setMinWidth(Button.USE_PREF_SIZE);
            connect.getStyleClass().add("small");
            connect.setAccessibleText("Connect to " + reader.name());
            connect.setOnAction(event -> session.connect(reader.address()));
            row.getChildren().add(connect);
        }
        return row;
    }
}
