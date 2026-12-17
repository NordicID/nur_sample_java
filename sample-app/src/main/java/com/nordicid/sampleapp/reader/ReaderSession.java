package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.AccSensorRangeData;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiTransport;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.nurapi.NurEventInventory;
import com.nordicid.sampleapp.reader.ReaderStatus.State;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Owns the connection to the reader. All commands to the connected reader go through this class.
 *
 * <p>A NurApi command blocks until the reader answers, so it must not run on the thread of the user interface.
 * This class runs all commands on one worker thread, in the order in which they were given. The methods here
 * return at once and can be called from any thread.
 *
 * <p>The fields that are not {@code final} belong to the worker thread.
 */
public final class ReaderSession implements AutoCloseable {
    /** A network reader can close a connection that is not used for a minute. */
    private static final int PING_INTERVAL_S = 10;
    private static final int MAX_RECONNECT_DELAY_S = 30;
    private static final String CONNECTION_LOST = "The connection to the reader was lost.";

    private final ScheduledExecutorService worker =
            Executors.newSingleThreadScheduledExecutor(task -> new Thread(task, "reader"));
    private final List<Consumer<ReaderStatus>> statusListeners = new CopyOnWriteArrayList<>();
    private final List<ReaderEvents> eventListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> closingListeners = new CopyOnWriteArrayList<>();

    /** The connected reader, or null. */
    private NurApi api;
    /** The accessories of the connected reader, or null. */
    private AccessoryExtension accessories;
    private ReaderAddress address;
    private boolean autoReconnect = true;
    /** The next attempt to connect again, or null. */
    private ScheduledFuture<?> reconnect;

    public ReaderSession() {
        worker.scheduleWithFixedDelay(this::checkConnection, PING_INTERVAL_S, PING_INTERVAL_S, TimeUnit.SECONDS);
    }

    /** Adds a listener for the connection. It is called on the worker thread, so it must return quickly. */
    public void addStatusListener(Consumer<ReaderStatus> listener) {
        statusListeners.add(listener);
    }

    /**
     * Adds a listener for the events of all readers that are connected later. It is called on a thread of NurApi,
     * see {@link ReaderEvents}. The session passes on only the events that the application uses.
     */
    public void addEventListener(ReaderEvents listener) {
        eventListeners.add(listener);
    }

    /**
     * Adds a listener that is called before the user closes a connection. The commands that it gives still reach
     * the reader. It is called on the thread that closes the connection, so it must return quickly.
     */
    public void addClosingListener(Runnable listener) {
        closingListeners.add(listener);
    }

    /** Selects if a lost connection is opened again. Switching it off also ends the attempts that are going on. */
    public void setAutoReconnect(boolean enabled) {
        post(() -> {
            autoReconnect = enabled;
            if (!enabled && reconnect != null) {
                cancelReconnect();
                publish(State.DISCONNECTED, CONNECTION_LOST);
            }
        });
    }

    /** Connects to a reader. If another one is connected, that connection is closed first. */
    public void connect(ReaderAddress newAddress) {
        closingListeners.forEach(Runnable::run);
        post(() -> {
            closeReader();
            address = newAddress;
            publish(State.CONNECTING, null);
            try {
                open();
            } catch (Exception | LinkageError e) { // LinkageError: the native code of a transport is missing
                publish(State.DISCONNECTED, explainFailure(e));
            }
        });
    }

    public void disconnect() {
        closingListeners.forEach(Runnable::run);
        post(() -> {
            closeReader();
            publish(State.DISCONNECTED, null);
        });
    }

    /** Something to do with the connected reader. */
    @FunctionalInterface
    public interface Command<T> {
        T run(NurApi api) throws Exception;
    }

    /**
     * Runs a command on the worker thread.
     *
     * @return the result. It fails with the exception of the command, or with an {@link IllegalStateException} if
     *         no reader is connected or the session is closed.
     */
    public <T> CompletableFuture<T> run(Command<T> command) {
        CompletableFuture<T> result = new CompletableFuture<>();
        boolean accepted = post(() -> {
            if (api == null) {
                result.completeExceptionally(new IllegalStateException("No reader is connected."));
                return;
            }
            try {
                result.complete(command.run(api));
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        if (!accepted) {
            result.completeExceptionally(new IllegalStateException("The connection is closed."));
        }
        return result;
    }

    /** Something to do with the accessories of the connected reader. */
    @FunctionalInterface
    public interface AccessoryCommand<T> {
        T run(AccessoryExtension accessories) throws Exception;
    }

    /**
     * Runs a command for the accessories, in the same way as {@link #run}.
     *
     * <p>Do not create an {@link AccessoryExtension} in a command of your own. NurApi sends the events of the
     * accessories only to the newest one.
     */
    public <T> CompletableFuture<T> runAccessory(AccessoryCommand<T> command) {
        return run(connected -> command.run(accessories));
    }

    /** Switches a handheld reader off, and closes the connection. Without that, the session would connect again. */
    public void powerOff() {
        closingListeners.forEach(Runnable::run);
        post(() -> {
            if (api != null) {
                try {
                    accessories.powerDown();
                } catch (Exception e) {
                    // The reader can be off before it has answered.
                }
                closeReader();
                publish(State.DISCONNECTED, null);
            }
        });
    }

    /** Disconnects and ends the worker thread. The program can end only after that, but this does not wait for it. */
    @Override
    public void close() {
        closingListeners.forEach(Runnable::run);
        post(() -> {
            closeReader();
            worker.shutdown();
        });
    }

    /** @return false if the session is closed. Events of the reader can still come then. */
    private boolean post(Runnable task) {
        try {
            worker.execute(task);
            return true;
        } catch (RejectedExecutionException e) {
            return false;
        }
    }

    /** Connects to the reader at {@link #address}. */
    private void open() throws Exception {
        NurApiTransport transport = address.createTransport();
        NurApi newApi = new NurApi(transport);
        // Before connect(), or the first events are lost.
        newApi.setListener(new ReaderEvents() {
            @Override
            public void disconnectedEvent() {
                eventListeners.forEach(ReaderEvents::disconnectedEvent);
                post(() -> connectionLost(newApi));
            }

            @Override
            public void logEvent(int level, String text) {
                eventListeners.forEach(listener -> listener.logEvent(level, text));
            }

            @Override
            public void inventoryStreamEvent(NurEventInventory event) {
                eventListeners.forEach(listener -> listener.inventoryStreamEvent(event));
            }

            @Override
            public void inventoryExtendedStreamEvent(NurEventInventory event) {
                eventListeners.forEach(listener -> listener.inventoryExtendedStreamEvent(event));
            }

            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                eventListeners.forEach(listener -> listener.IOChangeEvent(event));
            }
        });
        AccessoryExtension newAccessories = new AccessoryExtension(newApi);
        ReaderEvents accessoryEvents = new ReaderEvents() {
            @Override
            public void onBarcodeResult(AccBarcodeResult result) {
                eventListeners.forEach(listener -> listener.onBarcodeResult(result));
            }

            @Override
            public void onRangeData(AccSensorRangeData event) {
                eventListeners.forEach(listener -> listener.onRangeData(event));
            }
        };
        newAccessories.registerBarcodeResultListener(accessoryEvents);
        newAccessories.registerSensorEventListener(accessoryEvents);
        ReaderDetails details;
        try {
            // newApi.connect() would do this too, but it does not tell why the transport failed.
            transport.connect();
            newApi.connect();
            details = ReaderDetails.read(newApi, newAccessories);
        } catch (Exception | LinkageError e) {
            newApi.dispose();
            throw e;
        }
        api = newApi;
        accessories = newAccessories;
        publish(new ReaderStatus(State.CONNECTED, address, details, null));
    }

    /** Closes the connection, and gives up opening a lost one again. */
    private void closeReader() {
        cancelReconnect();
        if (api == null) {
            return;
        }
        NurApi closing = api;
        api = null;
        accessories = null;
        try {
            closing.disconnect(); // also asks the reader to stop its streams, which dispose() does not do
        } catch (Exception e) {
            // The reader does not answer any more. The connection is closed below in any case.
        }
        closing.dispose(); // ends the threads of NurApi, which would keep the program running
    }

    private void cancelReconnect() {
        if (reconnect != null) {
            reconnect.cancel(false);
            reconnect = null;
        }
    }

    /** NurApi does not notice a network that has stopped working. Only a command does. */
    private void checkConnection() {
        if (api == null) {
            return;
        }
        try {
            api.ping();
        } catch (Exception e) {
            connectionLost(api);
        }
    }

    /** @param lost the connection that was lost. The event can be late, when there is already a new one. */
    private void connectionLost(NurApi lost) {
        if (api != lost) {
            return;
        }
        closeReader();
        if (autoReconnect) {
            publish(State.RECONNECTING, CONNECTION_LOST);
            reconnectAfter(1);
        } else {
            publish(State.DISCONNECTED, CONNECTION_LOST);
        }
    }

    /** Waits longer after each attempt, so that a reader that is switched off does not cause constant traffic. */
    private void reconnectAfter(int delaySeconds) {
        reconnect = worker.schedule(() -> {
            reconnect = null;
            try {
                open();
            } catch (Exception | LinkageError e) {
                reconnectAfter(Math.min(2 * delaySeconds, MAX_RECONNECT_DELAY_S));
            }
        }, delaySeconds, TimeUnit.SECONDS);
    }

    private void publish(State state, String problem) {
        publish(new ReaderStatus(state, address, null, problem));
    }

    private void publish(ReaderStatus status) {
        statusListeners.forEach(listener -> listener.accept(status));
    }

    /** The transport says what is wrong. NurApi gives only the step that failed, in the text of the exception. */
    private static String explainFailure(Throwable e) {
        String message = String.valueOf(e.getMessage());
        if (message.contains("connFailedAt 3")) {
            return "The connection is open, but no reader answers. Check that the address or port is the one of the"
                    + " reader. On a serial port, the speed of the module must be " + NurApi.DEFAULT_BAUDRATE + ".";
        }
        if (message.contains("connFailedAt 0")) {
            return "The reader answers, but reading its settings failed. Try again.";
        }
        return "Connecting failed: " + message + ". Check that the reader is on and that the address is correct.";
    }
}
