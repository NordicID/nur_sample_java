package com.nordicid.sampleapp.accessory;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Reads barcodes with the barcode reader of a handheld reader, and controls its aiming light.
 *
 * <p>{@link AccessoryExtension#readBarcodeAsync} returns at once, and the result comes later as an event. Any other
 * command can interrupt the reading in between. A read here therefore keeps the worker thread of the
 * {@link ReaderSession} until the result has come, so that all other commands wait.
 */
public final class BarcodeService {
    /** The limits of the reader. */
    public static final int MIN_TIMEOUT_MS = 500;
    public static final int MAX_TIMEOUT_MS = 20_000;
    /** The time that the reader has for sending the result after it has stopped reading. */
    private static final int ANSWER_TIME_MS = 2000;

    private final ReaderSession session;
    /** The newest read, which may have ended already. */
    private volatile Read newest = new Read();
    private volatile boolean aimingLight;

    /** One attempt to read. The events and the user complete it from other threads. */
    private static final class Read {
        private final CompletableFuture<AccBarcodeResult> result = new CompletableFuture<>();
        private final CompletableFuture<Void> cancelled = new CompletableFuture<>();
    }

    public BarcodeService(ReaderSession session) {
        this.session = session;
        session.addEventListener(new ReaderEvents() {
            @Override
            public void onBarcodeResult(AccBarcodeResult result) {
                newest.result.complete(result);
            }

            @Override
            public void disconnectedEvent() {
                AccBarcodeResult ended = new AccBarcodeResult(); // the reader cannot send one any more
                ended.status = NurApiErrors.NOT_READY;
                newest.result.complete(ended);
            }
        });
        session.addStatusListener(status -> {
            if (status.isConnected() && status.details().accessories().barcodeReader() && aimingLight) {
                setAimingLight(false); // still on from before the connection was lost
            }
        });
        session.addClosingListener(() -> {
            cancel();
            if (aimingLight) {
                setAimingLight(false);
            }
        });
    }

    /**
     * Starts to read a barcode. Wait for the result before you start the next one.
     *
     * @param timeoutMs how long the reader tries
     * @param encoding  the name of the character encoding of the barcode
     */
    public CompletableFuture<BarcodeResult> read(int timeoutMs, String encoding) {
        Read read = new Read();
        newest = read;
        return session.runAccessory(accessories -> {
            if (read.cancelled.isDone()) {
                return BarcodeResult.CANCELLED; // before the reader could start
            }
            accessories.setBarcodeDecodingScheme(encoding);
            accessories.readBarcodeAsync(timeoutMs);
            return waitForResult(read, accessories, timeoutMs);
        });
    }

    private BarcodeResult waitForResult(Read read, AccessoryExtension accessories, int timeoutMs)
            throws Exception {
        try {
            CompletableFuture.anyOf(read.result, read.cancelled)
                    .get(timeoutMs + ANSWER_TIME_MS, TimeUnit.MILLISECONDS);
            if (!read.result.isDone()) {
                stopReading(accessories);
            }
            AccBarcodeResult result = read.result.get(ANSWER_TIME_MS, TimeUnit.MILLISECONDS);
            return BarcodeResult.of(result, read.cancelled.isDone());
        } catch (TimeoutException e) {
            if (read.cancelled.isDone()) {
                return BarcodeResult.CANCELLED;
            }
            throw new TimeoutException("The barcode reader did not answer. Try again.");
        }
    }

    /**
     * Some readers ignore {@link AccessoryExtension#cancelBarcodeAsync} and go on reading until the timeout.
     * Switching the aiming light off ends the read in them.
     */
    private void stopReading(AccessoryExtension accessories) throws Exception {
        accessories.cancelBarcodeAsync();
        accessories.imagerAIM(false);
        if (aimingLight) {
            accessories.imagerAIM(true); // as the user has chosen
        }
    }

    /** Ends the read that is going on. Its result is then usually {@code CANCELLED}. */
    public void cancel() {
        newest.cancelled.complete(null);
    }

    /** Switches the aiming light on or off. It is off after each new connection. */
    public CompletableFuture<Void> setAimingLight(boolean on) {
        aimingLight = on;
        return session.runAccessory(accessories -> {
            accessories.imagerAIM(on);
            return null;
        });
    }
}
