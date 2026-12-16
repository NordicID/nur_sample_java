package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.AntennaMapping;
import com.nordicid.nurapi.Gen2XConfig;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurIRConfig;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.inventory.ReaderSettings;
import com.nordicid.sampleapp.inventory.ReaderSettings.RssiRange;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderSession.Command;
import com.nordicid.sampleapp.tag.MemoryBank;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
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
    /** The most words that the reader can read from each tag during the inventory. */
    private static final int MAX_READ_WORDS = 32;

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
    private Button applyButton;
    @FXML
    private Button storeButton;
    @FXML
    private Button resetButton;
    @FXML
    private Label messageLabel;

    /** The boxes of the antennas by the number of the antenna. */
    private final Map<Integer, CheckBox> antennaBoxes = new LinkedHashMap<>();
    private List<Tab> allPages;
    private ReaderSession session;
    private Runnable settingsChanged;
    /** The settings of the connected reader, or null. */
    private Loaded loaded;

    /** Everything that the pages show about the reader. What it does not have is null. */
    private record Loaded(NurRespDevCaps capabilities, AntennaMapping[] antennas, String region,
                          ReaderSettings settings, NurIRConfig inventoryRead, Gen2XConfig gen2x) {
        static Loaded from(NurApi api) throws Exception {
            NurRespDevCaps capabilities = api.getDeviceCaps();
            return new Loaded(capabilities, api.getAntennaMapping(), api.getRegionInfo().name,
                    ReaderSettings.read(api), capabilities.hasInventoryRead() ? api.getIRConfig() : null,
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
        setUpSpinner(readCountSpinner, 1, MAX_READ_WORDS, 1);
        for (Spinner<Integer> spinner : List.of(inventoryMinSpinner, inventoryMaxSpinner, readMinSpinner,
                readMaxSpinner, writeMinSpinner, writeMaxSpinner)) {
            setUpSpinner(spinner, -128, 0, 1);
        }
        for (Spinner<Integer> spinner : List.of(readTimeoutSpinner, writeTimeoutSpinner, sleepSpinner)) {
            setUpSpinner(spinner, 0, 0xFFFF, 50);
        }
        filtersController.filtersProperty().addListener(property -> showSummary());
        setShown(body, false);
    }

    /** @param changed is called when the settings of the reader have been replaced by others */
    void start(ReaderSession readerSession, InventoryService service, Runnable changed) {
        session = readerSession;
        settingsChanged = changed;
        filtersController.filtersProperty().addListener((property, before, now) -> service.setFilters(now));
        service.addStatusListener(status -> Platform.runLater(() -> body.setDisable(status.running())));
    }

    /** Reads the settings from the reader. */
    void load() {
        session.run(Loaded::from).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                loaded = result;
                showLoaded();
            } else {
                showMessage("Reading the settings failed: " + failure.getMessage(), true);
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

    private void showInventoryRead(NurIRConfig config) {
        readBox.setSelected(config.IsRunning);
        // A reader that has never used this has no valid values yet.
        boolean valid = config.irWordCount > 0;
        readBankBox.setValue(valid ? MemoryBank.values()[config.irBank] : MemoryBank.TID);
        readAddressSpinner.getValueFactory().setValue(valid ? config.irAddr : 0);
        readCountSpinner.getValueFactory().setValue(valid ? config.irWordCount : 6);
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
        ReaderSettings earlier = loaded.settings();
        ReaderSettings settings = new ReaderSettings(powerBox.getValue().value(), profileBox.getValue().value(), mask,
                selectedAntennaBox.getValue().value(), range(inventoryMinSpinner, inventoryMaxSpinner),
                range(readMinSpinner, readMaxSpinner), range(writeMinSpinner, writeMaxSpinner),
                readTimeoutSpinner.getValue(), writeTimeoutSpinner.getValue(), powerSaveBox.getValue().value(),
                sleepSpinner.getValue());
        NurIRConfig inventoryRead = loaded.inventoryRead() == null ? null : inventoryRead();
        run("Settings applied. They last until the reader restarts.", api -> {
            settings.write(api, earlier);
            if (inventoryRead != null) {
                api.setIRConfig(inventoryRead);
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

    private NurIRConfig inventoryRead() {
        NurIRConfig config = new NurIRConfig();
        config.IsRunning = readBox.isSelected();
        config.irType = NurApi.IRTYPE_EPCDATA;
        config.irBank = readBankBox.getValue().number();
        config.irAddr = readAddressSpinner.getValue();
        config.irWordCount = readCountSpinner.getValue();
        return config;
    }

    @FXML
    private void store() {
        if (Dialogs.confirm(body, "Store to flash", "The settings that the reader uses now are stored in it, and"
                + " replace the stored ones. The reader uses them also after a restart.", "Store")) {
            run("Settings stored.", api -> {
                api.storeSetup(NurApi.STORE_ALL);
                return null;
            });
        }
    }

    @FXML
    private void resetToFactory() {
        if (Dialogs.confirm(body, "Factory reset", "All settings of the reader get their default values, also the"
                + " stored ones and those that this application does not show. This cannot be undone.", "Reset")) {
            run("The reader has its default settings.", api -> {
                api.factoryReset(FACTORY_RESET_CODE);
                return null;
            });
        }
    }

    /** Runs a command that changes the settings, and then shows what the reader uses. */
    private void run(String success, Command<Void> command) {
        showMessage(null, false);
        session.run(command).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                showMessage(success, false);
            } else {
                showMessage("The reader did not accept the settings: " + failure.getMessage(), true);
            }
            settingsChanged.run();
        }));
    }

    private void showMessage(String text, boolean problem) {
        messageLabel.setText(text);
        messageLabel.getStyleClass().setAll("label", problem ? "problem" : "help");
    }
}
