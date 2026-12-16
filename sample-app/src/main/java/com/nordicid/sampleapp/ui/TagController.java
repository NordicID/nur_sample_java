package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApi;
import com.nordicid.sampleapp.inventory.TagRecord;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.tag.MemoryBank;
import com.nordicid.sampleapp.tag.TagAccess;
import com.nordicid.sampleapp.tag.TagException;
import com.nordicid.sampleapp.tag.TagId;
import com.nordicid.sampleapp.tag.TagInput;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.function.Consumer;

import static com.nordicid.sampleapp.ui.Nodes.addRow;
import static com.nordicid.sampleapp.ui.Nodes.setShown;
import static com.nordicid.sampleapp.ui.Nodes.showMessage;

/** The dialog that inspects one tag: its identity, its memory and its signal strength. */
public class TagController {
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    @FXML
    private Label epcLabel;
    @FXML
    private TextField passwordField;
    @FXML
    private TabPane pages;
    @FXML
    private GridPane identityGrid;
    /** Shown only if the tag did not answer. */
    @FXML
    private Button tryAgainButton;
    @FXML
    private TextField newEpcField;
    @FXML
    private Button writeEpcButton;
    @FXML
    private Label identityMessage;
    @FXML
    private ComboBox<MemoryBank> bankBox;
    @FXML
    private Button writeButton;
    @FXML
    private Label bankHelp;
    @FXML
    private Label memoryMessage;
    @FXML
    private ScrollPane memoryPane;
    @FXML
    private Tab signalTab;
    @FXML
    private Label signalLabel;
    @FXML
    private LineChart<Number, Number> signalChart;
    @FXML
    private NumberAxis sampleAxis;
    @FXML
    private GridPane signalGrid;

    private final HexEditor memory = new HexEditor();
    private Label tidValue;
    private Label pcValue;

    private ReaderSession session;
    private Consumer<String> epcReplaced;
    private SignalMonitor signal;
    private byte[] epc;
    /** The TID that the tag sent with FastID, or empty. */
    private byte[] fastIdTid;
    /** Set on the worker thread of the session when the tag has answered for the first time. */
    private volatile TagId tagId;
    private boolean busy;

    /**
     * What the tag has after writing.
     *
     * @param content what the bank has now, or null if it is not known or has not changed
     * @param problem why writing failed, or null if it did not
     */
    private record WriteResult(byte[] content, String problem) {
    }

    /** A command for the tag of the dialog. */
    @FunctionalInterface
    private interface TagCommand<T> {
        T run(TagAccess tag) throws Exception;
    }

    /**
     * Opens the dialog, and returns when it has been closed.
     *
     * @param owner       a node of the main window
     * @param epcReplaced gets the old EPC when the tag has got a new one
     */
    static void open(Node owner, ReaderSession session, TagRecord tag, Consumer<String> epcReplaced) {
        FXMLLoader loader = new FXMLLoader(TagController.class.getResource("tag.fxml"));
        Parent content;
        try {
            content = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e); // the file is a part of the application
        }
        TagController controller = loader.getController();

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Tag");
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        Dialogs.useStyleOf(owner, dialog);
        // A command for the tag ends soon, and its result can be important.
        dialog.setOnCloseRequest(event -> {
            if (controller.busy) {
                event.consume();
            }
        });
        controller.start(session, tag, epcReplaced);
        dialog.showAndWait();
        controller.signal.stop();
    }

    @FXML
    private void initialize() {
        bankBox.getItems().setAll(MemoryBank.values());
        memoryPane.setContent(memory);
        setShown(tryAgainButton, false);
        writeButton.disableProperty().bind(memory.changedProperty().not());
    }

    private void start(ReaderSession readerSession, TagRecord tag, Consumer<String> replaced) {
        session = readerSession;
        epcReplaced = replaced;
        tidValue = addRow(identityGrid, "TID", tag.tid());
        pcValue = addRow(identityGrid, "PC", "%04X".formatted(tag.pc()));
        addRow(identityGrid, "First seen", TagTable.formatTime(tag.firstSeen()));
        addRow(identityGrid, "Last seen", TagTable.formatTime(tag.lastSeen()));
        addRow(identityGrid, "Reads", String.valueOf(tag.reads()));
        addRow(identityGrid, "RSSI", "%d dBm, from %d to %d".formatted(tag.rssi(), tag.minRssi(), tag.maxRssi()));
        addRow(identityGrid, "Antenna", tag.antenna());

        signal = new SignalMonitor(session, api -> accessTo(api, 0).measureRssi(), signalLabel, signalChart,
                sampleAxis, signalGrid);
        signalTab.selectedProperty().addListener((property, before, selected) -> {
            if (selected) {
                signal.start();
            } else {
                signal.stop();
            }
        });
        fastIdTid = HEX.parseHex(tag.tid());
        showEpc(HEX.parseHex(tag.epc()));
        bankBox.setValue(MemoryBank.USER);
        readIdentity();
    }

    private void showEpc(byte[] newEpc) {
        epc = newEpc;
        epcLabel.setText(HEX.formatHex(epc));
        newEpcField.setText(HEX.formatHex(epc));
    }

    /** The tag is identified once, and after that all commands use the same one, see {@link TagAccess}. */
    private TagAccess accessTo(NurApi api, int password) throws Exception {
        if (tagId == null) {
            tagId = TagAccess.identify(api, epc, fastIdTid);
        }
        return new TagAccess(api, tagId, password);
    }

    @FXML
    private void readIdentity() {
        run(identityMessage, tag -> tagId, this::showIdentity);
    }

    private void showIdentity(TagId identity) {
        tidValue.setText(HEX.formatHex(identity.tid()));
        pcValue.setText(HEX.formatHex(identity.pc()));
        writeEpcButton.setDisable(!identity.hasSerialNumber());
        if (!identity.hasSerialNumber()) {
            showMessage(identityMessage, "The EPC of this tag cannot be changed here, because the tag has no serial"
                    + " number to select it by.", false);
        }
    }

    @FXML
    private void writeEpc() {
        byte[] newEpc;
        try {
            newEpc = TagInput.parseEpc(newEpcField.getText());
        } catch (IllegalArgumentException e) {
            showMessage(identityMessage, e.getMessage(), true);
            return;
        }
        String oldText = HEX.formatHex(epc);
        String newText = HEX.formatHex(newEpc);
        if (Arrays.equals(newEpc, epc) || !Dialogs.confirm(epcLabel, "Write EPC",
                "Old EPC: " + oldText + "\nNew EPC: " + newText, "Write")) {
            return;
        }
        run(identityMessage, tag -> {
            tagId = tag.writeEpc(newEpc);
            return tagId;
        }, identity -> {
            showEpc(newEpc);
            showIdentity(identity);
            memory.show(new byte[0], false);
            epcReplaced.accept(oldText);
            showMessage(identityMessage, "The tag has the new EPC.", false);
        });
    }

    @FXML
    private void showBank() {
        memory.show(new byte[0], false);
        showMessage(memoryMessage, "", false);
        bankHelp.setText(switch (bankBox.getValue()) {
            case RESERVED -> "The kill password in words 0 and 1, and the access password in words 2 and 3.";
            case EPC -> "The CRC in word 0, the PC in word 1, and then the EPC. Write the EPC on the Identity page.";
            case TID -> "The type and the serial number of the chip. It cannot be changed.";
            case USER -> "Free for any use. Many tags do not have it.";
        });
    }

    @FXML
    private void readMemory() {
        MemoryBank bank = bankBox.getValue();
        run(memoryMessage, tag -> tag.read(bank), content -> {
            memory.show(content, bank == MemoryBank.USER);
            showMessage(memoryMessage, content.length == 0 ? "The tag does not have this memory bank."
                    : content.length / 2 + " words read.", false);
        });
    }

    @FXML
    private void writeMemory() {
        MemoryBank bank = bankBox.getValue();
        byte[] before = memory.getOriginal();
        byte[] after = memory.getContent();
        run(memoryMessage, tag -> {
            try {
                tag.write(bank, before, after);
                return new WriteResult(after, null);
            } catch (TagException e) {
                boolean readAgain = e.canHaveChangedTag() && !TagAccess.isReaderGone(e);
                return new WriteResult(readAgain ? readIfPossible(tag, bank) : null, e.getMessage());
            }
        }, result -> {
            if (result.content() != null) {
                memory.show(result.content(), true);
            }
            showMessage(memoryMessage, result.problem() == null ? "The changes are on the tag." : result.problem(),
                    result.problem() != null);
        });
    }

    private static byte[] readIfPossible(TagAccess tag, MemoryBank bank) {
        try {
            return tag.read(bank);
        } catch (Exception e) {
            return null; // the page then still shows what the user has typed
        }
    }

    /**
     * Runs a command for the tag, and shows on the page if it fails. The pages cannot be used until it has ended.
     *
     * @param done gets the result on the JavaFX thread
     */
    private <T> void run(Label message, TagCommand<T> command, Consumer<T> done) {
        int password;
        try {
            password = TagInput.parsePassword(passwordField.getText());
        } catch (IllegalArgumentException e) {
            showMessage(message, e.getMessage(), true);
            return;
        }
        showMessage(message, "Waiting for the tag…", false);
        setBusy(true);
        session.run(api -> command.run(accessTo(api, password)))
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    setBusy(false);
                    setShown(tryAgainButton, tagId == null);
                    if (failure == null) {
                        showMessage(message, "", false);
                        done.accept(result);
                    } else {
                        showMessage(message, TagAccess.explain(failure), true);
                    }
                }));
    }

    private void setBusy(boolean nowBusy) {
        busy = nowBusy;
        pages.setDisable(nowBusy);
    }
}
