package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApi;
import com.nordicid.sampleapp.inventory.TagRecord;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.tag.MemoryBank;
import com.nordicid.sampleapp.tag.TagAccess;
import com.nordicid.sampleapp.tag.TagInput;
import com.nordicid.sampleapp.tag.Tid;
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
    private byte[] epc;
    private SignalMonitor signal;

    /** What the tag has besides the results of the inventory. */
    private record Identity(byte[] tid, byte[] epcBank) {
    }

    /**
     * What the tag has after writing.
     *
     * @param content the content of the bank, or null if it could not be read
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
        controller.start(session, tag, epcReplaced);
        dialog.showAndWait();
        controller.signal.stop();
    }

    @FXML
    private void initialize() {
        bankBox.getItems().setAll(MemoryBank.values());
        memoryPane.setContent(memory);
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

        signal = new SignalMonitor(session, signalLabel, signalChart, sampleAxis, signalGrid);
        signalTab.selectedProperty().addListener((property, before, selected) -> {
            if (selected) {
                signal.start(epc);
            } else {
                signal.stop();
            }
        });
        showEpc(HEX.parseHex(tag.epc()));
        bankBox.setValue(MemoryBank.USER);
        readIdentity("");
    }

    private void showEpc(byte[] newEpc) {
        epc = newEpc;
        epcLabel.setText(HEX.formatHex(epc));
        newEpcField.setText(HEX.formatHex(epc));
    }

    /** @param message what to show when the identity has been read */
    private void readIdentity(String message) {
        run(identityMessage, tag -> new Identity(tag.read(MemoryBank.TID), tag.read(MemoryBank.EPC)), identity -> {
            tidValue.setText(HEX.formatHex(identity.tid()));
            pcValue.setText(HEX.formatHex(identity.epcBank(), 2, 4)); // after the CRC
            boolean writable = Tid.isSerializedAt(identity.tid(), 0);
            writeEpcButton.setDisable(!writable);
            show(identityMessage, writable ? message : "The EPC of this tag cannot be changed here, because the TID"
                    + " has no serial number to select the tag by.", false);
        });
    }

    @FXML
    private void writeEpc() {
        byte[] newEpc;
        try {
            newEpc = TagInput.parseEpc(newEpcField.getText());
        } catch (IllegalArgumentException e) {
            show(identityMessage, e.getMessage(), true);
            return;
        }
        String oldText = HEX.formatHex(epc);
        String newText = HEX.formatHex(newEpc);
        if (Arrays.equals(newEpc, epc) || !Dialogs.confirm(epcLabel, "Write EPC",
                "Old EPC: " + oldText + "\nNew EPC: " + newText, "Write")) {
            return;
        }
        run(identityMessage, tag -> {
            tag.writeEpc(newEpc);
            return null;
        }, result -> {
            showEpc(newEpc);
            memory.show(new byte[0], false);
            epcReplaced.accept(oldText);
            readIdentity("The tag has the new EPC.");
        });
    }

    @FXML
    private void showBank() {
        memory.show(new byte[0], false);
        show(memoryMessage, "", false);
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
            show(memoryMessage, content.length == 0 ? "The tag does not have this memory bank."
                    : content.length / 2 + " words read.", false);
        });
    }

    @FXML
    private void writeMemory() {
        MemoryBank bank = bankBox.getValue();
        byte[] before = memory.getOriginal();
        byte[] after = memory.getContent();
        run(memoryMessage, tag -> {
            String problem = null;
            try {
                tag.write(bank, before, after);
            } catch (Exception e) {
                problem = TagAccess.explain(e);
            }
            return new WriteResult(readIfPossible(tag, bank), problem);
        }, result -> {
            if (result.content() != null) {
                memory.show(result.content(), true); // after a failure, the tag can have a part of the changes
            }
            show(memoryMessage, result.problem() == null ? "The changes are on the tag." : result.problem(),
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
            show(message, e.getMessage(), true);
            return;
        }
        byte[] tagEpc = epc;
        show(message, "Waiting for the tag…", false);
        pages.setDisable(true);
        session.run((NurApi api) -> command.run(new TagAccess(api, tagEpc, password)))
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    pages.setDisable(false);
                    if (failure == null) {
                        show(message, "", false);
                        done.accept(result);
                    } else {
                        show(message, TagAccess.explain(failure), true);
                    }
                }));
    }

    private static void show(Label message, String text, boolean problem) {
        message.setText(text);
        message.getStyleClass().setAll("label", problem ? "problem" : "help");
    }
}
