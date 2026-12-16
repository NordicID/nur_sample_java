package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.AntennaMapping;
import com.nordicid.nurapi.Gen2XConfig;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.sampleapp.inventory.InventoryRead;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.inventory.ReaderSettings;
import com.nordicid.sampleapp.inventory.ReaderSettings.RssiRange;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderSession.Command;
import com.nordicid.sampleapp.tag.MemoryBank;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.setUpSpinner;

/** The settings of the reader and the filters, above the inventory. */
public class SettingsController {
    /** The reader accepts only this value, so that a program does not reset it by mistake. */
    private static final int FACTORY_RESET_CODE = 0x994F6B32;
    private static final int MAX_WORD_ADDRESS = 100_000;

    @FXML
    private ToggleButton openButton;
    @FXML
    private Label summaryLabel;
    @FXML
    private Node body;
    @FXML
    private TabPane pages;
    @FXML
    private ComboBox<Choice> powerBox;
    @FXML
    private Node profilePane;
    @FXML
    private ComboBox<Choice> profileBox;
    @FXML
    private FlowPane antennaPane;
    @FXML
    private ComboBox<Choice> selectedAntennaBox;
    @FXML
    private FiltersController filtersController;
    @FXML
    private Tab readPage;
    @FXML
    private CheckBox readBox;
    @FXML
    private ComboBox<MemoryBank> readBankBox;
    @FXML
    private Spinner<Integer> readAddressSpinner;
    @FXML
    private Spinner<Integer> readCountSpinner;
    @FXML
    private Spinner<Integer> inventoryMinSpinner;
    @FXML
    private Spinner<Integer> inventoryMaxSpinner;
    @FXML
    private Spinner<Integer> readMinSpinner;
    @FXML
    private Spinner<Integer> readMaxSpinner;
    @FXML
    private Spinner<Integer> writeMinSpinner;
    @FXML
    private Spinner<Integer> writeMaxSpinner;
    @FXML
    private Spinner<Integer> readTimeoutSpinner;
    @FXML
    private Spinner<Integer> writeTimeoutSpinner;
    @FXML
    private ComboBox<Choice> powerSaveBox;
    @FXML
    private Node sleepPane;
    @FXML
    private Spinner<Integer> sleepSpinner;
    @FXML
    private Tab gen2xPage;
    @FXML
    private Gen2xController gen2xController;
    @FXML
    private Label messageLabel;

    /** The boxes of the antennas by the number of the antenna. */
    private final Map<Integer, CheckBox> antennaBoxes = new LinkedHashMap<>();
    private List<Tab> allPages;
    private ReaderSession session;
    private Runnable settingsChanged;
    /** The settings of the connected reader, or null until they have been read. */
    private Loaded loaded;
    private boolean inventoryRunning;

    /** Everything that the pages show about the reader. What it does not have is null. */
    private record Loaded(NurRespDevCaps capabilities, AntennaMapping[] antennas, String region,
                          ReaderSettings settings, InventoryRead inventoryRead, Gen2XConfig gen2x) {
        static Loaded from(NurApi api) throws Exception {
            NurRespDevCaps capabilities = api.getDeviceCaps();
            return new Loaded(capabilities, api.getAntennaMapping(), api.getRegionInfo().name,
                    ReaderSettings.read(api), capabilities.hasInventoryRead() ? InventoryRead.read(api) : null,
                    capabilities.hasGen2X() ? api.getGen2XConfig() : null);
        }

        /** The level is not the power but how much less than full power it is. */
        int powerInDbm(int txLevel) {
            return capabilities.maxTxdBm - txLevel * capabilities.txAttnStep;
        }
    }

    @FXML
    private void initialize() {
        allPages = List.copyOf(pages.getTabs());
        profileBox.getItems().setAll(
                new Choice(NurApi.RFPROFILE_ROBUST, "Robust"),
                new Choice(NurApi.RFPROFILE_NOMINAL, "Nominal"),
                new Choice(NurApi.RFPROFILE_HIGHSPEED, "High speed"),
                new Choice(NurApi.RFPROFILE_HIGHSPEED_2, "High speed 2"),
                new Choice(NurApi.RFPROFILE_FAST, "Fast"),
                new Choice(NurApi.RFPROFILE_AUTOSET, "Auto"));
        powerSaveBox.getItems().setAll(
                new Choice(NurApi.AUTOPER_OFF, "None"),
                new Choice(NurApi.AUTOPER_100MS, "Up to 100 ms without tags"),
                new Choice(NurApi.AUTOPER_500MS, "Up to 500 ms without tags"),
                new Choice(NurApi.AUTOPER_1000MS, "Up to 1000 ms without tags"),
                new Choice(NurApi.AUTOPER_FORCE_100MS, "Always 100 ms"),
                new Choice(NurApi.AUTOPER_FORCE_500MS, "Always 500 ms"),
                new Choice(NurApi.AUTOPER_FORCE_1000MS, "Always 1000 ms"));
        readBankBox.getItems().setAll(MemoryBank.values());
        setUpSpinner(readAddressSpinner, 0, MAX_WORD_ADDRESS, 1);
        setUpSpinner(readCountSpinner, 1, InventoryRead.MAX_WORDS, 1);
        for (Spinner<Integer> spinner : List.of(inventoryMinSpinner, inventoryMaxSpinner, readMinSpinner,
                readMaxSpinner, writeMinSpinner, writeMaxSpinner)) {
            setUpSpinner(spinner, -128, 0, 1);
        }
        for (Spinner<Integer> spinner : List.of(readTimeoutSpinner, writeTimeoutSpinner, sleepSpinner)) {
            setUpSpinner(spinner, 0, 0xFFFF, 50);
        }
        filtersController.filtersProperty().addListener(property -> showSummary());
        for (Node field : List.of(readBankBox, readAddressSpinner, readCountSpinner)) {
            field.disableProperty().bind(readBox.selectedProperty().not());
        }
        setShown(body, false);
        enableBody();
    }

    /** @param changed is called when the settings of the reader have been replaced by others */
    void start(ReaderSession readerSession, InventoryService service, Runnable changed) {
        session = readerSession;
        settingsChanged = changed;
        filtersController.filtersProperty().addListener((property, before, now) -> service.setFilters(now));
        service.addStatusListener(status -> Platform.runLater(() -> {
            inventoryRunning = status.running();
            enableBody();
        }));
    }

    private void enableBody() {
        body.setDisable(loaded == null || inventoryRunning);
    }

    /** Reads the settings from the reader. Until that is done, they cannot be changed. */
    void load() {
        loaded = null;
        enableBody();
        session.run(Loaded::from).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                loaded = result;
                showLoaded();
                enableBody();
            } else {
                showMessage("Reading the settings failed: " + failure.getMessage()
                        + ". Disconnect and connect again.", true);
            }
        }));
    }

    @FXML
    private void open() {
        setShown(body, openButton.isSelected());
    }

    private void showLoaded() {
        NurRespDevCaps capabilities = loaded.capabilities();
        ReaderSettings settings = loaded.settings();
        pages.getTabs().setAll(allPages);
        if (loaded.inventoryRead() == null) {
            pages.getTabs().remove(readPage);
        } else {
            showInventoryRead(loaded.inventoryRead());
        }
        if (loaded.gen2x() == null) {
            pages.getTabs().remove(gen2xPage);
        } else {
            gen2xController.show(loaded.gen2x());
        }

        powerBox.getItems().setAll(IntStream.range(0, capabilities.txSteps)
                .mapToObj(level -> new Choice(level, loaded.powerInDbm(level) + " dBm")).toList());
        Choice.select(powerBox, settings.txLevel());
        setShown(profilePane, capabilities.hasRfProfile());
        Choice.select(profileBox, settings.rfProfile());
        showAntennas();

        inventoryMinSpinner.getValueFactory().setValue(settings.inventoryRssi().min());
        inventoryMaxSpinner.getValueFactory().setValue(settings.inventoryRssi().max());
        readMinSpinner.getValueFactory().setValue(settings.readRssi().min());
        readMaxSpinner.getValueFactory().setValue(settings.readRssi().max());
        writeMinSpinner.getValueFactory().setValue(settings.writeRssi().min());
        writeMaxSpinner.getValueFactory().setValue(settings.writeRssi().max());
        readTimeoutSpinner.getValueFactory().setValue(settings.readTimeoutMs());
        writeTimeoutSpinner.getValueFactory().setValue(settings.writeTimeoutMs());

        Choice.select(powerSaveBox, settings.powerSave());
        setShown(sleepPane, capabilities.hasSleep());
        sleepSpinner.getValueFactory().setValue(settings.sleepAfterMs());
        showSummary();
    }

    private void showAntennas() {
        antennaBoxes.clear();
        selectedAntennaBox.getItems().setAll(new Choice(NurApi.ANTENNAID_AUTOSELECT, "All in use"));
        for (AntennaMapping antenna : loaded.antennas()) {
            CheckBox box = new CheckBox(antenna.name);
            box.setSelected((loaded.settings().antennaMask() & 1 << antenna.antennaId) != 0);
            antennaBoxes.put(antenna.antennaId, box);
            selectedAntennaBox.getItems().add(new Choice(antenna.antennaId, antenna.name));
        }
        antennaPane.getChildren().setAll(antennaBoxes.values());
        Choice.select(selectedAntennaBox, loaded.settings().selectedAntenna());
    }

    private void showInventoryRead(InventoryRead config) {
        readBox.setSelected(config.active());
        readBankBox.setValue(config.bank());
        readAddressSpinner.getValueFactory().setValue(config.address());
        readCountSpinner.getValueFactory().setValue(config.words());
    }

    private void showSummary() {
        int filters = filtersController.filtersProperty().get().size();
        String filterText = filters == 0 ? "No filters" : filters == 1 ? "1 filter" : filters + " filters";
        if (loaded == null) {
            summaryLabel.setText(filterText);
            return;
        }
        ReaderSettings settings = loaded.settings();
        String profile = loaded.capabilities().hasRfProfile() ? "  ·  " + profileBox.getValue() : "";
        summaryLabel.setText(loaded.powerInDbm(settings.txLevel()) + " dBm  ·  " + loaded.region() + profile
                + "  ·  " + filterText);
    }

    @FXML
    private void apply() {
        int mask = selectedAntennas();
        if (mask == 0) {
            showMessage("Select at least one antenna.", true);
            return;
        }
        Gen2XConfig gen2x;
        try {
            gen2x = loaded.gen2x() == null ? null : gen2xController.read();
        } catch (IllegalArgumentException e) {
            showMessage(e.getMessage(), true);
            return;
        }
        ReaderSettings settings = new ReaderSettings(powerBox.getValue().value(), profileBox.getValue().value(), mask,
                selectedAntennaBox.getValue().value(), range(inventoryMinSpinner, inventoryMaxSpinner),
                range(readMinSpinner, readMaxSpinner), range(writeMinSpinner, writeMaxSpinner),
                readTimeoutSpinner.getValue(), writeTimeoutSpinner.getValue(), powerSaveBox.getValue().value(),
                sleepSpinner.getValue());
        InventoryRead inventoryRead = loaded.inventoryRead() == null ? null : new InventoryRead(readBox.isSelected(),
                loaded.inventoryRead().type(), readBankBox.getValue(), readAddressSpinner.getValue(),
                readCountSpinner.getValue());
        boolean writeInventoryRead = inventoryRead != null && !inventoryRead.equals(loaded.inventoryRead());
        run("Settings applied. They last until the reader restarts.",
                "The reader did not accept all settings. Check the values", api -> {
            settings.write(api);
            if (writeInventoryRead) {
                inventoryRead.write(api);
            }
            if (gen2x != null) {
                api.setGen2XConfig(gen2x);
            }
            return null;
        });
    }

    /** Antennas that the reader has no name for stay as they are. */
    private int selectedAntennas() {
        int mask = loaded.settings().antennaMask();
        for (Map.Entry<Integer, CheckBox> antenna : antennaBoxes.entrySet()) {
            int bit = 1 << antenna.getKey();
            mask = antenna.getValue().isSelected() ? mask | bit : mask & ~bit;
        }
        return mask;
    }

    private static RssiRange range(Spinner<Integer> min, Spinner<Integer> max) {
        return new RssiRange(min.getValue(), max.getValue());
    }

    @FXML
    private void store() {
        if (Dialogs.confirm(body, "Store to flash", "The settings that the reader uses now are stored in it, and"
                + " replace the stored ones. The reader uses them also after a restart.", "Store")) {
            run("Settings stored.", "Storing the settings failed. Try again", api -> {
                api.storeSetup(NurApi.STORE_ALL);
                return null;
            });
        }
    }

    @FXML
    private void resetToFactory() {
        if (Dialogs.confirm(body, "Factory reset", "All settings of the reader get their default values, also the"
                + " stored ones and those that this application does not show. This cannot be undone.", "Reset")) {
            run("The reader has its default settings.", "The factory reset failed. Try again", api -> {
                api.factoryReset(FACTORY_RESET_CODE);
                api.getModuleSetup(0); // NurApi keeps a copy of the settings, and this reads them again
                return null;
            });
        }
    }

    /** Runs a command that changes the settings, and then shows what the reader uses. */
    private void run(String success, String problem, Command<Void> command) {
        showMessage(null, false);
        session.run(command).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                showMessage(success, false);
            } else {
                showMessage(problem + ": " + failure.getMessage(), true);
            }
            settingsChanged.run();
        }));
    }

    private void showMessage(String text, boolean problem) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().setAll("label", problem ? "problem" : "help");
    }
}
