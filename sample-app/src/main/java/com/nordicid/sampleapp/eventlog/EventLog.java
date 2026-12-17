package com.nordicid.sampleapp.eventlog;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.nurapi.NurEventInventory;
import com.nordicid.sampleapp.accessory.DistanceService;
import com.nordicid.sampleapp.diagnostics.GpioPin;
import com.nordicid.sampleapp.inventory.InventoryService;
import com.nordicid.sampleapp.inventory.InventoryStatus;
import com.nordicid.sampleapp.reader.ReaderEvents;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.reader.ReaderStatus;

import java.util.function.Consumer;

/**
 * Writes the events of the reader and the application as lines of text.
 *
 * <p>The events come on several threads, so the methods are synchronized. That also keeps the lines in order.
 */
public final class EventLog {
    public enum Type {
        CONNECTION("Connection"),
        INVENTORY("Inventory"),
        ACCESSORIES("Accessories"),
        GPIO("GPIO"),
        ERROR("Errors");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** @param time when the event came, in milliseconds as {@link System#currentTimeMillis()} gives it */
    public record Entry(long time, Type type, String text) {
    }

    private final Consumer<Entry> output;
    private final InventorySummary inventorySummary = new InventorySummary();
    private boolean inventoryRunning;

    /** @param output gets each new line. It is called on the thread of the event, so it must return quickly. */
    public EventLog(ReaderSession session, InventoryService inventory, Consumer<Entry> output) {
        this.output = output;
        session.addStatusListener(this::logStatus);
        inventory.addStatusListener(this::logInventoryStatus);
        session.addEventListener(new ReaderEvents() {
            @Override
            public void inventoryStreamEvent(NurEventInventory event) {
                logInventory(event);
            }

            @Override
            public void inventoryExtendedStreamEvent(NurEventInventory event) {
                logInventory(event);
            }

            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                logChange(event);
            }

            @Override
            public void onBarcodeResult(AccBarcodeResult result) {
                log(Type.ACCESSORIES, result.status == NurApiErrors.NUR_SUCCESS
                        ? "Barcode " + result.strBarcode : "No barcode was read");
            }

            @Override
            public void logEvent(int level, String text) {
                log(Type.ERROR, "NurApi: " + text); // by default NurApi logs only errors
            }
        });
    }

    private synchronized void log(Type type, String text) {
        output.accept(new Entry(System.currentTimeMillis(), type, text));
    }

    private void logStatus(ReaderStatus status) {
        String address = status.address() == null ? "" : " " + status.address().text();
        log(status.problem() == null ? Type.CONNECTION : Type.ERROR,
                status.state().label() + address + (status.problem() == null ? "" : ". " + status.problem()));
    }

    private synchronized void logInventoryStatus(InventoryStatus status) {
        if (status.problem() != null) {
            log(Type.ERROR, status.problem());
        }
        if (status.running() != inventoryRunning) {
            inventoryRunning = status.running();
            if (inventoryRunning) {
                log(Type.INVENTORY, "Inventory started");
            } else {
                logSummary(inventorySummary.end());
                log(Type.INVENTORY, "Inventory stopped");
            }
        }
    }

    private synchronized void logInventory(NurEventInventory event) {
        logSummary(inventorySummary.add(event, System.currentTimeMillis()));
    }

    private void logSummary(String summary) {
        if (summary != null) {
            log(Type.INVENTORY, summary);
        }
    }

    private void logChange(NurEventIOChange event) {
        boolean on = ReaderEvents.isOn(event);
        if (ReaderEvents.isTriggerEvent(event)) {
            log(Type.ACCESSORIES, on ? "Trigger pressed" : "Trigger released");
        } else if (DistanceService.isDistanceEvent(event)) {
            log(Type.ACCESSORIES, on ? "Object detected" : "Object gone");
        } else if (ReaderEvents.isGpioEvent(event)) {
            log(Type.GPIO, GpioPin.name(event.source) + (on ? " on" : " off"));
        } else {
            log(Type.ACCESSORIES, "Source " + event.source + (on ? " on" : " off"));
        }
    }
}
