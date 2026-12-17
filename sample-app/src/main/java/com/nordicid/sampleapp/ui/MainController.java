package com.nordicid.sampleapp.ui;

import com.nordicid.sampleapp.inventory.InventoryModel;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.List;

/** The main window: the header, the sidebar, the tabs and the status bar. */
public class MainController {
    /** Selects the dark colours in {@code brady.css}. */
    static final String DARK_THEME = "dark";

    @FXML
    private Parent root;
    @FXML
    private Label connectionBadge;
    @FXML
    private Button themeButton;
    /** The names of these are the {@code fx:id} of the included part and "Controller". */
    @FXML
    private SidebarController sidebarController;
    @FXML
    private InventoryController inventoryController;
    @FXML
    private BarcodeController barcodeController;
    @FXML
    private DistanceController distanceController;
    @FXML
    private DiagnosticsController diagnosticsController;
    @FXML
    private EventLogController eventLogController;
    @FXML
    private TabPane tabPane;
    @FXML
    private Tab inventoryTab;
    @FXML
    private Tab barcodeTab;
    @FXML
    private Tab distanceTab;
    @FXML
    private Tab diagnosticsTab;
    @FXML
    private Tab eventLogTab;
    @FXML
    private Label statusLabel;
    @FXML
    private Label sensorLabel;

    @FXML
    private void initialize() {
        showThemeButton(false);
        show(ReaderStatus.NOT_CONNECTED);
    }

    /** Connects the window to the session. Call this once, after the window has been loaded. */
    public void start(ReaderSession session) {
        // The session calls its listeners on its own thread, and only the JavaFX thread may change the window.
        session.addStatusListener(status -> Platform.runLater(() -> show(status)));
        sidebarController.start(session);
        InventoryModel model = new InventoryModel();
        InventoryService inventory = new InventoryService(session, model);
        inventoryController.start(session, model, inventory);
        barcodeController.start(session, inventory);
        distanceController.start(session, inventory);
        diagnosticsController.start(session, inventory);
        eventLogController.start(session, inventory);
        sensorLabel.textProperty().bind(distanceController.backgroundUse());
        tabPane.getSelectionModel().selectedItemProperty().addListener((property, before, tab) -> {
            barcodeController.setOpen(tab == barcodeTab);
            distanceController.setOpen(tab == distanceTab);
            diagnosticsController.setOpen(tab == diagnosticsTab);
        });
    }

    private void show(ReaderStatus status) {
        String state = status.state().label();
        connectionBadge.setText(status.isConnected() ? state + " — " + status.details().name() : state);
        statusLabel.setText(status.isConnected() ? status.address().text() : "No reader connected");
        sidebarController.show(status);
        inventoryController.show(status);
        barcodeController.show(status);
        distanceController.show(status);
        diagnosticsController.show(status);
        showTabs(status); // last, because hiding a tab closes its pane
    }

    /** Shows only the tabs that the reader has a use for. */
    private void showTabs(ReaderStatus status) {
        List<Tab> tabs = new ArrayList<>();
        tabs.add(inventoryTab);
        if (status.isConnected() && status.details().accessories().barcodeReader()) {
            tabs.add(barcodeTab);
        }
        if (status.isConnected() && status.details().accessories().distanceSensor()) {
            tabs.add(distanceTab);
        }
        tabs.add(diagnosticsTab);
        tabs.add(eventLogTab);

        if (tabPane.getTabs().equals(tabs)) {
            return;
        }
        Tab selected = tabPane.getSelectionModel().getSelectedItem();
        tabPane.getTabs().setAll(tabs);
        tabPane.getSelectionModel().select(tabs.contains(selected) ? selected : inventoryTab);
    }

    @FXML
    private void switchTheme() {
        boolean dark = !root.getStyleClass().contains(DARK_THEME);
        if (dark) {
            root.getStyleClass().add(DARK_THEME);
        } else {
            root.getStyleClass().remove(DARK_THEME);
        }
        showThemeButton(dark);
    }

    /** The button shows the theme that it switches to. */
    private void showThemeButton(boolean dark) {
        themeButton.setText(dark ? "Light theme" : "Dark theme");
        themeButton.setGraphic(new FontIcon(dark ? FontAwesomeSolid.SUN : FontAwesomeSolid.MOON));
    }
}
