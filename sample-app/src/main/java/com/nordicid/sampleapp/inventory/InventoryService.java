package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.Gen2XConfig;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.nurapi.NurEventInventory;
import com.nordicid.nurapi.NurInventoryExtended;
import com.nordicid.nurapi.NurInventoryExtendedFilter;
import com.nordicid.nurapi.NurRespInventory;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderSession.Command;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Runs the inventory, once or without a break, and puts the results in an {@link InventoryModel}.
 *
 * <p>The methods return at once, and can be called from any thread. The fields that are not {@code final} or
 * {@code volatile} belong to the worker thread of the {@link ReaderSession}.
 */
public final class InventoryService {
    private final ReaderSession session;
    private final InventoryModel model;
    private final List<Consumer<InventoryStatus>> listeners = new CopyOnWriteArrayList<>();

    private volatile List<TagFilter> filters = List.of();
    private volatile boolean triggerEnabled = true;
    /** How many parts of the application need the reader for themselves. */
    private final AtomicInteger pauses = new AtomicInteger();
    /** The reader of the running stream. The events need it, and come on another thread. */
    private volatile NurApi streamApi;
    private boolean running;
    /** The running stream has filters. It has other commands than one without. */
    private boolean filtered;
    /** Who has started the running stream. */
    private Starter startedBy;

    public InventoryService(ReaderSession session, InventoryModel model) {
        this.session = session;
        this.model = model;
        session.addStatusListener(status -> {
            if (!status.isConnected() && running) {
                endRun(); // the session shows why the connection ended
            }
        });
        session.addClosingListener(() -> {
            if (streamApi != null) {
                stop(); // some readers go on without a connection
            }
        });
        session.addEventListener(new ReaderEvents() {
            @Override
            public void inventoryStreamEvent(NurEventInventory event) {
                handleStreamEvent(event);
            }

            @Override
            public void inventoryExtendedStreamEvent(NurEventInventory event) {
                handleStreamEvent(event);
            }

            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                handleTrigger(event);
            }
        });
    }

    /** Adds a listener, which is called when an inventory starts, ends or fails. It must return quickly. */
    public void addStatusListener(Consumer<InventoryStatus> listener) {
        listeners.add(listener);
    }

    /** Sets the filters for the next inventory. With an empty list, all tags are read. */
    public void setFilters(List<TagFilter> newFilters) {
        filters = List.copyOf(newFilters);
    }

    /** Selects if the trigger of a handheld reader runs the inventory. */
    public void setTriggerEnabled(boolean enabled) {
        triggerEnabled = enabled;
    }

    /** Ends the inventory, and does not let the reader start it. Each call needs a {@link #resume} of its own. */
    public void pause() {
        pauses.incrementAndGet();
        stop();
    }

    /** Lets the trigger and the distance sensor start the inventory again. This does not start it. */
    public void resume() {
        pauses.decrementAndGet();
    }

    /** Forgets the earlier tags and reads tags until {@link #stop}. Does nothing if that is already going on. */
    public void start(Starter starter) {
        if (isPausedFor(starter)) {
            return; // or it would start after the pause
        }
        execute("The inventory did not start", api -> {
            if (running && startedBy == Starter.SENSOR && starter == Starter.TRIGGER) {
                startedBy = starter; // or the inventory could end while the trigger is still pressed
            }
            if (running || isPausedFor(starter)) {
                return null;
            }
            api.clearIdBuffer(); // forget the tags of earlier inventories
            boolean fastId = usesFastId(api);
            long now = System.currentTimeMillis();
            model.clear(now);
            model.start(fastId, now);
            running = true;
            startedBy = starter;
            filtered = !filters.isEmpty();
            streamApi = api; // before the command, because the first event can come before it returns
            try {
                if (filtered) {
                    api.startInventoryExtendedStream(filteredInventory(api), TagFilter.toNurFilters(filters));
                } else {
                    api.startInventoryStream();
                }
            } catch (Exception e) {
                endRun();
                throw e;
            }
            publish();
            return null;
        });
    }

    /** Ends the inventory, whoever has started it. Does nothing if none is running. */
    public void stop() {
        stop(Starter.USER);
    }

    /** Ends the inventory. The trigger and the sensor end only one that they have started themselves. */
    public void stop(Starter starter) {
        execute("The inventory did not stop", api -> {
            if (!running || starter != Starter.USER && starter != startedBy) {
                return null;
            }
            endRun(); // first, so that a late event does not start the stream again
            if (filtered) {
                api.stopInventoryExtendedStream();
            } else {
                api.stopInventoryStream();
            }
            return null;
        });
    }

    /** Runs one inventory and adds its tags to the earlier ones. Does nothing while a stream is running. */
    public void runOnce(Starter starter) {
        if (isPausedFor(starter)) {
            return;
        }
        execute("The inventory failed", api -> {
            if (running || isPausedFor(starter)) {
                return null;
            }
            api.clearIdBuffer();
            model.start(usesFastId(api), System.currentTimeMillis());
            try {
                NurInventoryExtendedFilter[] nurFilters = TagFilter.toNurFilters(filters);
                NurRespInventory result = nurFilters.length == 0 ? api.inventory()
                        : api.inventoryExtended(filteredInventory(api), nurFilters, nurFilters.length);
                if (result.numTagsFound > 0) { // without tags, fetchTags() would throw an exception
                    api.fetchTags(); // copies the tags from the reader to the storage of NurApi
                }
                model.add(takeTags(api), result.roundsDone, result.collisions, result.Q, System.currentTimeMillis());
            } finally {
                model.stop(System.currentTimeMillis());
            }
            publish();
            return null;
        });
    }

    private boolean isPausedFor(Starter starter) {
        return pauses.get() > 0 && starter != Starter.USER;
    }

    private void execute(String failure, Command<Void> command) {
        session.run(command).exceptionally(e -> {
            listeners.forEach(listener -> listener.accept(
                    new InventoryStatus(false, failure + ": " + e.getMessage())));
            return null;
        });
    }

    private static boolean usesFastId(NurApi api) throws Exception {
        return api.getDeviceCaps().hasGen2X() && (api.getGen2XConfig().flags & Gen2XConfig.FAST_ID) != 0;
    }

    /** A filtered inventory does not use the settings of the reader, so give it the same ones. */
    private static NurInventoryExtended filteredInventory(NurApi api) throws Exception {
        InventorySetup setup = InventorySetup.read(api);
        NurInventoryExtended parameters = new NurInventoryExtended(setup.q(), setup.session(), setup.rounds());
        parameters.inventoryTarget = setup.target();
        parameters.inventorySelState = NurApi.INVSELSTATE_SL; // only the tags that the filters have selected
        return parameters;
    }

    /** Called on the thread of the NurApi events. */
    private void handleStreamEvent(NurEventInventory event) {
        NurApi api = streamApi;
        if (api == null) {
            return;
        }
        model.add(takeTags(api), event.roundsDone, event.collisions, event.Q, System.currentTimeMillis());
        if (event.stopped) {
            execute("The inventory stopped", this::startAgain);
        }
    }

    /** The reader ends every stream after about 20 seconds, so a longer one must be started again. */
    private Void startAgain(NurApi api) throws Exception {
        if (running) {
            try {
                if (filtered) {
                    api.startInventoryExtendedStream(); // with the same filters
                } else {
                    api.startInventoryStream();
                }
            } catch (Exception e) {
                endRun();
                throw e;
            }
        }
        return null;
    }

    /** The trigger of a handheld reader runs the inventory for as long as it is pressed. */
    private void handleTrigger(NurEventIOChange event) {
        if (!ReaderEvents.isTriggerEvent(event)) {
            return;
        }
        if (!ReaderEvents.isOn(event)) {
            stop(Starter.TRIGGER); // also if the trigger has got another use while it was pressed
        } else if (triggerEnabled) {
            start(Starter.TRIGGER);
        }
    }

    private void endRun() {
        running = false;
        streamApi = null;
        model.stop(System.currentTimeMillis());
        publish();
    }

    private void publish() {
        InventoryStatus status = new InventoryStatus(running, null);
        listeners.forEach(listener -> listener.accept(status));
    }

    /** Moves the tags out of the storage of NurApi, so that the next result has only the tags seen after this one. */
    private static List<NurTag> takeTags(NurApi api) {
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
