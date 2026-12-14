package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespInventory;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

import java.util.List;

/**
 * Runs an inventory of only the tags whose EPC starts with the given digits.
 *
 * <p>The tags do the filtering: the others do not answer at all. With many tags in range this is much
 * faster than to read them all and ignore most of them.
 *
 * <p>What you need: a reader and some tags. {@link SimpleInventory} shows their EPCs.
 *
 * <p>Run it with the start of the EPC, here for the reader on USB and for another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=InventorySelect --args="E280"
 * ./gradlew run --console=plain -q -Psample=InventorySelect --args="tcp://192.168.1.110 E280"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#filters">Filters</a>
 */
public class InventorySelect {
    /** The EPC bank starts with the words CRC and PC. The EPC comes after them, at bit 32. */
    private static final int EPC_START_BIT = 32;

    public static void main(String[] args) throws Exception {
        List<String> arguments = ReaderConnection.withoutReader(args);
        // Whole bytes, and at most 31 of them, because the reader accepts 255 bits.
        if (arguments.isEmpty() || !arguments.get(0).matches("([0-9A-Fa-f]{2}){1,31}")) {
            System.out.println("Give the start of the EPC as an argument: 2 to 62 hexadecimal digits,"
                    + " an even number of them. Example: E280");
            return;
        }
        byte[] epcStart = NurApi.hexStringToByteArray(arguments.get(0));

        NurApi api = ReaderConnection.open(args, new ReaderEvents(), 1);
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            api.clearIdBuffer(); // forget the tags of earlier inventories

            // Rounds and Q are 0, so the reader selects them. Use true instead of false to find the tags that
            // do not match.
            NurRespInventory result = api.inventorySelect(0, 0, NurApi.SESSION_S0, false,
                    NurApi.BANK_EPC, EPC_START_BIT, epcStart.length * 8, epcStart);
            System.out.println("Matching tags: " + result.numTagsFound);
            if (result.numTagsFound == 0) {
                return; // fetchTags() would throw an exception
            }

            api.fetchTags(); // copies the tags from the reader to the storage
            NurTagStorage tags = api.getStorage();
            for (int i = 0; i < tags.size(); i++) {
                NurTag tag = tags.get(i);
                System.out.println(tag.getEpcString() + "  " + tag.getRssi() + " dBm");
            }
        } catch (Exception e) {
            System.out.println("Inventory failed: " + e);
        } finally {
            api.dispose();
        }
    }
}
