package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurIRConfig;
import com.nordicid.sampleapp.tag.MemoryBank;

/**
 * The setting to read the memory of each tag during the inventory.
 *
 * @param type    one of the {@code NurApi.IRTYPE_*} values
 * @param address the first word to read
 * @param words   how many words of 16 bits to read
 */
public record InventoryRead(boolean active, int type, MemoryBank bank, int address, int words) {
    /** The most words that the reader can read from each tag. */
    public static final int MAX_WORDS = 32;

    /** What to suggest for a reader that has not used this yet: a TID with a serial number. */
    private static final InventoryRead NOT_USED =
            new InventoryRead(false, NurApi.IRTYPE_EPCDATA, MemoryBank.TID, 0, 6);

    public static InventoryRead read(NurApi api) throws Exception {
        NurIRConfig config = api.getIRConfig();
        return config.irWordCount == 0 ? NOT_USED : new InventoryRead(config.IsRunning, config.irType,
                MemoryBank.of(config.irBank), config.irAddr, config.irWordCount);
    }

    public void write(NurApi api) throws Exception {
        if (active) {
            api.setIRConfig(type, bank.number(), address, words);
        } else {
            api.setIRState(false);
        }
    }
}
