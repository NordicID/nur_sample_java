package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurIRConfig;
import com.nordicid.nurapi.NurRespInventory;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

/**
 * Runs an inventory that also reads a part of the memory of each tag, here the type of its chip.
 *
 * <p>This is much faster than to read each tag afterwards as in {@link ReadTag}. It is slower than
 * {@link SimpleInventory} though, and with many tags one inventory can miss some.
 *
 * <p>What you need: a reader and some tags near it.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=InventoryRead
 * ./gradlew run --console=plain -q -Psample=InventoryRead --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-data-with-the-inventory">
 * Reading data with the inventory</a>
 */
public class InventoryRead {
    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            NurIRConfig original = api.getIRConfig();
            try {
                // The first two words of the TID bank have the manufacturer and model of the chip. They are the
                // same in all tags of one type. The address and length are in words of 16 bits.
                api.setIRConfig(NurApi.IRTYPE_EPCDATA, NurApi.BANK_TID, 0, 2);
                showTags(api);
            } finally {
                // The setting stays on until the reader restarts, and would slow down all later inventories. If it
                // was off, this only turns it off: the reader keeps the new address and length, but does not use
                // them.
                api.setIRConfig(original);
            }
        } catch (Exception e) {
            System.out.println("Inventory failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private static void showTags(NurApi api) throws Exception {
        api.clearIdBuffer(); // forget the tags of earlier inventories
        NurRespInventory result = api.inventory();
        System.out.println("Tags found: " + result.numTagsFound);
        if (result.numTagsFound == 0) {
            return; // fetchTags() would throw an exception
        }

        api.fetchTags(); // copies the tags and their data from the reader to the storage
        NurTagStorage tags = api.getStorage();
        for (int i = 0; i < tags.size(); i++) {
            NurTag tag = tags.get(i);
            byte[] tid = tag.getIrData(); // null if the reader got the EPC of the tag but not the data
            System.out.println(tag.getEpcString() + "  TID "
                    + (tid == null ? "not read" : NurApi.byteArrayToHexString(tid)));
        }
    }
}
