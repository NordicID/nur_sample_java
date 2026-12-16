package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.Gen2XConfig;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import static com.nordicid.sampleapp.ui.Nodes.setShown;

/** The settings of Gen2X, the Impinj extensions to the Gen2 protocol. */
public class Gen2xController {
    @FXML
    private ComboBox<Choice> modeBox;
    @FXML
    private CheckBox tagFocusBox;
    @FXML
    private CheckBox fastIdBox;
    @FXML
    private CheckBox powerBoostBox;
    @FXML
    private CheckBox crcBox;
    @FXML
    private CheckBox protectedModeBox;
    @FXML
    private Node pinPane;
    @FXML
    private PasswordField pinField;
    @FXML
    private CheckBox scanIdBox;
    @FXML
    private Node scanIdPane;
    @FXML
    private ComboBox<Choice> codeBox;
    @FXML
    private ComboBox<Choice> collisionBox;
    @FXML
    private ComboBox<Choice> protectionBox;
    @FXML
    private ComboBox<Choice> idTypeBox;
    @FXML
    private ComboBox<Choice> cryptoBox;
    @FXML
    private ComboBox<Choice> appSizeBox;
    @FXML
    private TextField appIdField;

    /** The configuration of the reader. */
    private Gen2XConfig current;

    @FXML
    private void initialize() {
        modeBox.getItems().setAll(
                new Choice(Gen2XConfig.INVENTORY_MODE_GEN2, "All Gen2 tags"),
                new Choice(Gen2XConfig.INVENTORY_MODE_GEN2X, "Only Gen2X tags"),
                new Choice(Gen2XConfig.INVENTORY_MODE_HYBRID, "Both, with Gen2X"));
        codeBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_CODE_TYPE_ANTIPODAL, "Antipodal"),
                new Choice(Gen2XConfig.SCAN_CODE_TYPE_CCONEHALF, "CC 1/2"),
                new Choice(Gen2XConfig.SCAN_CODE_TYPE_CCTHREEQUARTERS, "CC 3/4"));
        collisionBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_CR_TYPE_ID32, "ID32"),
                new Choice(Gen2XConfig.SCAN_CR_TYPE_ID16, "ID16"),
                new Choice(Gen2XConfig.SCAN_CR_TYPE_STOREDCRC, "StoredCRC"),
                new Choice(Gen2XConfig.SCAN_CR_TYPE_RN16, "RN16"));
        protectionBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_PROTECTION_TYPE_NONE, "None"),
                new Choice(Gen2XConfig.SCAN_PROTECTION_TYPE_PARITY, "Parity"),
                new Choice(Gen2XConfig.SCAN_PROTECTION_TYPE_CRC5, "CRC5"),
                new Choice(Gen2XConfig.SCAN_PROTECTION_TYPE_CRC5PLUS, "CRC5+"));
        idTypeBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_ID_TYPE_NOACKRESPONSE, "No answer to ACK"),
                new Choice(Gen2XConfig.SCAN_ID_TYPE_TMNPLUSTSN, "TMN and TSN"),
                new Choice(Gen2XConfig.SCAN_ID_TYPE_PART, "Part"),
                new Choice(Gen2XConfig.SCAN_ID_TYPE_FULL, "Full"));
        cryptoBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_CRYPTO_ALLTAGS, "All"),
                new Choice(Gen2XConfig.SCAN_CRYPTO_S1TAGSONLY, "Only S=1"));
        appSizeBox.getItems().setAll(
                new Choice(Gen2XConfig.SCAN_ID_APP_SIZE_BITS24, "24 bits"),
                new Choice(Gen2XConfig.SCAN_ID_APP_SIZE_BITS16, "16 bits"),
                new Choice(Gen2XConfig.SCAN_ID_APP_SIZE_BITS8, "8 bits"));

        protectedModeBox.selectedProperty().addListener((property, before, now) -> setShown(pinPane, now));
        scanIdBox.selectedProperty().addListener((property, before, now) -> setShown(scanIdPane, now));
        setShown(pinPane, false);
        setShown(scanIdPane, false);
    }

    void show(Gen2XConfig config) {
        current = config;
        Choice.select(modeBox, config.inventoryMode);
        tagFocusBox.setSelected((config.flags & Gen2XConfig.TAG_FOCUS) != 0);
        fastIdBox.setSelected((config.flags & Gen2XConfig.FAST_ID) != 0);
        powerBoostBox.setSelected((config.flags & Gen2XConfig.POWER_BOOST) != 0);
        crcBox.setSelected((config.flags & Gen2XConfig.CRC5CRC5PLUS) != 0);
        protectedModeBox.setSelected((config.flags & Gen2XConfig.PROTECTED_MODE) != 0);
        pinField.setText(Integer.toHexString(config.protectedModePin));
        scanIdBox.setSelected((config.flags & Gen2XConfig.SCAN_ID) != 0);
        Choice.select(codeBox, config.scanCodeType);
        Choice.select(collisionBox, config.scanCrType);
        Choice.select(protectionBox, config.scanProtectionType);
        Choice.select(idTypeBox, config.scanIdType);
        Choice.select(cryptoBox, config.scanCrypto);
        Choice.select(appSizeBox, config.scanIdAppSize);
        appIdField.setText(Integer.toHexString(config.scanIdAppId));
    }

    /** @throws IllegalArgumentException if a value that is shown is not valid. The message is for the user. */
    Gen2XConfig read() {
        Gen2XConfig config = new Gen2XConfig();
        config.flags = flag(tagFocusBox, Gen2XConfig.TAG_FOCUS)
                | flag(fastIdBox, Gen2XConfig.FAST_ID)
                | flag(powerBoostBox, Gen2XConfig.POWER_BOOST)
                | flag(crcBox, Gen2XConfig.CRC5CRC5PLUS)
                | flag(protectedModeBox, Gen2XConfig.PROTECTED_MODE)
                | flag(scanIdBox, Gen2XConfig.SCAN_ID);
        config.inventoryMode = modeBox.getValue().value();
        config.protectedModePin = protectedModeBox.isSelected()
                ? hexadecimal("PIN", pinField.getText()) : current.protectedModePin;
        config.scanCodeType = codeBox.getValue().value();
        config.scanCrType = collisionBox.getValue().value();
        config.scanProtectionType = protectionBox.getValue().value();
        config.scanIdType = idTypeBox.getValue().value();
        config.scanCrypto = cryptoBox.getValue().value();
        config.scanIdAppSize = appSizeBox.getValue().value();
        config.scanIdAppId = scanIdBox.isSelected()
                ? hexadecimal("App ID", appIdField.getText()) : current.scanIdAppId;
        return config;
    }

    private static int flag(CheckBox box, int flag) {
        return box.isSelected() ? flag : 0;
    }

    private static int hexadecimal(String name, String text) {
        try {
            return Integer.parseUnsignedInt(text.trim(), 16);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("The " + name + " must have 1 to 8 hexadecimal digits.");
        }
    }
}
