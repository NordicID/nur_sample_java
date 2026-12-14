package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurEventInventory;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads tags without a break for 30 seconds and shows each new tag once.
 *
 * <p>In a stream the reader runs one inventory after the other and sends the tags as events. Use it to
 * follow tags that come and go. For a single look at the tags in range, see {@link SimpleInventory}.
 *
 * <p>What you need: a reader and some tags. Move the tags in and out of range while it runs.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=InventoryStream
 * ./gradlew run --console=plain -q -Psample=InventoryStream --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#streaming-and-filters">
 * Streaming and filters</a>
 */
public class InventoryStream {
    private static final int DURATION_S = 30;

    private final NurApi api;

    /** Protects the fields below. Events come on a thread of NurApi and not on the main thread. */
    private final Object lock = new Object();
    private final Set<String> uniqueEpcs = new HashSet<>();
    private boolean running;

    private InventoryStream(NurApi api) {
        this.api = api;
    }

    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            new InventoryStream(api).run();
        } catch (Exception e) {
            System.out.println("Inventory failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private void run() throws Exception {
        api.setListener(new ReaderEvents() {
            @Override
            public void inventoryStreamEvent(NurEventInventory event) {
                handleEvent(event);
            }
        });
        api.clearIdBuffer(); // forget the tags of earlier inventories

        try {
            synchronized (lock) {
                running = true;
                api.startInventoryStream();
            }
            System.out.println("Reading tags for " + DURATION_S + " seconds. Press Enter to stop earlier.");
            long end = System.currentTimeMillis() + DURATION_S * 1000;
            while (System.currentTimeMillis() < end && System.in.available() == 0 && api.isConnected()) {
                Thread.sleep(100);
            }
        } finally {
            synchronized (lock) {
                running = false; // an event that comes after this does not start the stream again
                api.stopInventoryStream(); // dispose() does not stop it, so the reader would go on for a while
            }
        }
        System.out.println("Different tags: " + uniqueEpcs.size());
    }

    private void handleEvent(NurEventInventory event) {
        List<NurTag> tags = takeTags();
        synchronized (lock) {
            if (!running) {
                return;
            }
            for (NurTag tag : tags) {
                if (uniqueEpcs.add(tag.getEpcString())) {
                    System.out.println(uniqueEpcs.size() + ": " + tag.getEpcString() + "  " + tag.getRssi() + " dBm");
                }
            }
            if (event.stopped) {
                startAgain();
            }
        }
    }

    /** The reader ends every stream after about 20 seconds, so a longer one must be started again. */
    private void startAgain() {
        try {
            api.startInventoryStream();
        } catch (Exception e) {
            System.out.println("Cannot start the stream again: " + e);
        }
    }

    /** Moves the tags out of the storage of NurApi, so that the next event has only the tags seen after this one. */
    private List<NurTag> takeTags() {
        List<NurTag> tags = new ArrayList<>();
        NurTagStorage storage = api.getStorage();
        // NurApi adds tags to the storage on another thread. It cannot receive anything while it waits for
        // this lock, so only copy the tags here and use them afterwards.
        synchronized (storage) {
            for (int i = 0; i < storage.size(); i++) {
                tags.add(storage.get(i));
            }
            storage.clear();
        }
        return tags;
    }
}
