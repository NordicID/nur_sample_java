package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespInventory;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

/**
 * Runs one inventory and shows the tags in range.
 *
 * <p>What you need: a reader and some tags near it.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=SimpleInventory
 * ./gradlew run --console=plain -q -Psample=SimpleInventory --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#running-an-inventory">
 * Running an inventory</a>
 */
public class SimpleInventory {
    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            // The reader keeps the tags of earlier inventories until they are cleared.
            api.clearIdBuffer();

            // Uses the settings of the reader, such as its power and antennas. It can take some seconds.
            NurRespInventory result = api.inventory();

            // No tags is a normal result and not an error. A tag that was found a moment ago may also stay
            // quiet for some seconds, depending on the session setting of the reader.
            System.out.println("Tags found: " + result.numTagsFound);
            if (result.numTagsFound == 0) {
                return; // fetchTags() would throw an exception
            }

            // The tags are still in the reader. This copies them to the storage of NurApi.
            api.fetchTags();
            NurTagStorage tags = api.getStorage();
            for (int i = 0; i < tags.size(); i++) {
                NurTag tag = tags.get(i);
                System.out.println(tag.getEpcString() + "  " + tag.getRssi() + " dBm  " + tag.getPhysicalAntenna());
            }
        } catch (Exception e) {
            System.out.println("Inventory failed: " + e);
        } finally {
            api.dispose();
        }
    }
}
