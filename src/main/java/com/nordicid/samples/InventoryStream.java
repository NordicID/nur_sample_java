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
 * ./gradlew run --console=plain -Psample=InventoryStream
 * ./gradlew run --console=plain -Psample=InventoryStream --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#streaming-and-filters">
 * Streaming and filters</a>
 */
public class InventoryStream {
    private static final int DURATION_MS = 30000;

    private final NurApi api;
    private final Set<String> uniqueEpcs = new HashSet<>();

    /** Makes sure that an event does not start the stream again after {@link #stop()}. */
    private final Object streamLock = new Object();
    private boolean running;

    private InventoryStream(NurApi api) {
        this.api = api;
    }

    public static void main(String[] args) throws Exception {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            InventoryStream stream = new InventoryStream(api);
            stream.start();
            System.out.println("Reading tags for 30 seconds. Press Enter to stop earlier.");
            long end = System.currentTimeMillis() + DURATION_MS;
            while (System.currentTimeMillis() < end && System.in.available() == 0) {
                Thread.sleep(100);
            }
            stream.stop();
        } finally {
            api.dispose();
        }
    }

    private void start() throws Exception {
        api.setListener(new ReaderEvents() {
            @Override
            public void inventoryStreamEvent(NurEventInventory event) {
                showNewTags();
                if (event.stopped) {
                    restart();
                }
            }
        });
        api.clearIdBuffer(); // forget the tags of earlier inventories
        synchronized (streamLock) {
            running = true;
            api.startInventoryStream();
        }
    }

    private void stop() throws Exception {
        synchronized (streamLock) {
            running = false;
            api.stopInventoryStream(); // or the reader goes on after the program has ended
        }
        synchronized (uniqueEpcs) {
            System.out.println("Different tags: " + uniqueEpcs.size());
        }
    }

    /** The reader ends every stream after about 20 seconds, so a longer one must be started again. */
    private void restart() {
        synchronized (streamLock) {
            if (!running) {
                return;
            }
            try {
                api.startInventoryStream();
            } catch (Exception e) {
                System.out.println("Cannot start the stream again: " + e.getMessage());
            }
        }
    }

    private void showNewTags() {
        List<NurTag> tags = new ArrayList<>();
        NurTagStorage storage = api.getStorage();
        // NurApi adds tags to the storage on another thread. It cannot receive anything while it waits for
        // this lock, so only copy the tags here and use them afterwards.
        synchronized (storage) {
            for (int i = 0; i < storage.size(); i++) {
                tags.add(storage.get(i));
            }
            storage.clear(); // the next event has only the tags that are seen after this one
        }

        synchronized (uniqueEpcs) {
            for (NurTag tag : tags) {
                if (uniqueEpcs.add(tag.getEpcString())) {
                    System.out.println(uniqueEpcs.size() + ": " + tag.getEpcString() + "  " + tag.getRssi() + " dBm");
                }
            }
        }
    }
}
