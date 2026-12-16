package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiTransport;
import com.nordicid.sampleapp.reader.ReaderStatus.State;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Owns the connection to the reader. All use of {@link NurApi} in the application goes through this class.
 *
 * <p>A NurApi command blocks until the reader answers, so it must not run on the thread of the user interface.
 * This class runs all commands on one worker thread, in the order in which they were given. The methods here
 * return at once and can be called from any thread.
 *
 * <p>The fields without {@code volatile} or {@code final} belong to the worker thread.
 */
public final class ReaderSession implements AutoCloseable {
    /** A network reader can close a connection that is not used for a minute. */
    private static final int PING_INTERVAL_S = 10;
    private static final int MAX_RECONNECT_DELAY_S = 30;
    private static final String CONNECTION_LOST = "The connection to the reader was lost.";

    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1,
            task -> new Thread(task, "reader"),
            new ThreadPoolExecutor.DiscardPolicy()); // events can still come while the session closes
    private final List<Consumer<ReaderStatus>> listeners = new CopyOnWriteArrayList<>();

    private volatile boolean autoReconnect = true;

    /** The connected reader, or null. */
    private NurApi api;
    private ReaderAddress address;
    /** The next attempt to connect again, or null. */
    private ScheduledFuture<?> reconnect;

    public ReaderSession() {
        worker.scheduleWithFixedDelay(this::checkConnection, PING_INTERVAL_S, PING_INTERVAL_S, TimeUnit.SECONDS);
    }

    /** Adds a listener for the connection. It is called on the worker thread, so it must return quickly. */
    public void addStatusListener(Consumer<ReaderStatus> listener) {
        listeners.add(listener);
    }

    /** Selects if a lost connection is opened again. */
    public void setAutoReconnect(boolean enabled) {
        autoReconnect = enabled;
    }

    /** Connects to a reader. If another one is connected, that connection is closed first. */
    public void connect(ReaderAddress newAddress) {
        worker.execute(() -> {
            closeReader();
            address = newAddress;
            publish(State.CONNECTING, null);
            try {
                open(newAddress);
            } catch (Exception e) {
                publish(State.DISCONNECTED, explainFailure(e));
            }
        });
    }

    public void disconnect() {
        worker.execute(() -> {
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
     *         no reader is connected.
     */
    public <T> CompletableFuture<T> run(Command<T> command) {
        CompletableFuture<T> result = new CompletableFuture<>();
        worker.execute(() -> {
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
        return result;
    }

    /** Disconnects and ends the worker thread. The program can end only after that, but this does not wait for it. */
    @Override
    public void close() {
        worker.execute(() -> {
            closeReader();
            worker.shutdown();
        });
    }

    private void open(ReaderAddress readerAddress) throws Exception {
        NurApiTransport transport = readerAddress.createTransport();
        NurApi newApi = new NurApi(transport);
        // Before connect(), or the first events are lost.
        newApi.setListener(new ReaderEvents() {
            @Override
            public void disconnectedEvent() {
                worker.execute(() -> connectionLost(newApi));
            }
        });
        try {
            // newApi.connect() would do this too, but it does not tell why the transport failed.
            transport.connect();
            newApi.connect();
            ReaderDetails details = ReaderDetails.read(newApi);
            api = newApi;
            publish(new ReaderStatus(State.CONNECTED, address, details, null));
        } catch (Exception e) {
            newApi.dispose();
            throw e;
        }
    }

    /** Closes the connection, and gives up opening a lost one again. */
    private void closeReader() {
        if (reconnect != null) {
            reconnect.cancel(false);
            reconnect = null;
        }
        if (api == null) {
            return;
        }
        NurApi closing = api;
        api = null;
        try {
            closing.disconnect(); // also stops streams, which dispose() does not do
        } catch (Exception e) {
            // The reader does not answer any more. The connection is closed below in any case.
        }
        closing.dispose(); // ends the threads of NurApi, which would keep the program running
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
        reconnectAfter(1);
    }

    /** Waits longer after each attempt, so that a reader that is switched off does not cause constant traffic. */
    private void reconnectAfter(int delaySeconds) {
        if (!autoReconnect) {
            publish(State.DISCONNECTED, CONNECTION_LOST);
            return;
        }
        publish(State.RECONNECTING, CONNECTION_LOST);
        reconnect = worker.schedule(() -> {
            try {
                open(address);
            } catch (Exception e) {
                reconnectAfter(Math.min(2 * delaySeconds, MAX_RECONNECT_DELAY_S));
            }
        }, delaySeconds, TimeUnit.SECONDS);
    }

    private void publish(State state, String problem) {
        publish(new ReaderStatus(state, address, null, problem));
    }

    private void publish(ReaderStatus status) {
        listeners.forEach(listener -> listener.accept(status));
    }

    /** The transport says what is wrong. NurApi gives only the step that failed, in the text of the exception. */
    private static String explainFailure(Exception e) {
        String message = String.valueOf(e.getMessage());
        if (message.contains("connFailedAt 3")) {
            return "The connection is open, but no reader answers. Check that the address or port is the one of the"
                    + " reader. On a serial port, the speed of the module must be " + NurApi.DEFAULT_BAUDRATE + ".";
        }
        if (message.contains("connFailedAt 0")) {
            return "The reader answers, but reading its settings failed. Try again.";
        }
        return "Connecting failed: " + message;
    }
}
