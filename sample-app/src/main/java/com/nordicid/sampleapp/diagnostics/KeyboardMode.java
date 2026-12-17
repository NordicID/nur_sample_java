package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.AccConfig;
import com.nordicid.nurapi.AccessoryExtension;

/**
 * The settings of a handheld reader that types its results into the active window, as a keyboard does.
 *
 * @param maxTags how many tags the reader types at most after one press of the trigger
 */
public record KeyboardMode(boolean barcodes, int barcodeTimeoutMs, boolean tags, int tagTimeoutMs, int maxTags) {

    public static KeyboardMode read(AccessoryExtension accessories) throws Exception {
        AccConfig config = accessories.getConfig();
        return new KeyboardMode(config.getHidBarCode(), config.hidBarcodeTimeout, config.getHidRFID(),
                config.hidRFIDTimeout, config.hidRFIDMaxTags);
    }

    /** Writes the settings into the reader. The other settings in its configuration stay as they are. */
    public void write(AccessoryExtension accessories) throws Exception {
        AccConfig config = accessories.getConfig();
        config.setHidBarcode(barcodes);
        config.hidBarcodeTimeout = barcodeTimeoutMs;
        config.setHidRFID(tags);
        config.hidRFIDTimeout = tagTimeoutMs;
        config.hidRFIDMaxTags = maxTags;
        accessories.setConfig(config);
    }

    public boolean isOn() {
        return barcodes || tags;
    }
}
