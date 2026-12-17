package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.AccBarcodeResultListener;
import com.nordicid.nurapi.AccSensorChanged;
import com.nordicid.nurapi.AccSensorEventListener;
import com.nordicid.nurapi.AccSensorRangeData;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiListener;
import com.nordicid.nurapi.NurEventAutotune;
import com.nordicid.nurapi.NurEventClientInfo;
import com.nordicid.nurapi.NurEventDeviceInfo;
import com.nordicid.nurapi.NurEventEpcEnum;
import com.nordicid.nurapi.NurEventFrequencyHop;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.nurapi.NurEventInventory;
import com.nordicid.nurapi.NurEventNxpAlarm;
import com.nordicid.nurapi.NurEventProgrammingProgress;
import com.nordicid.nurapi.NurEventTagTrackingChange;
import com.nordicid.nurapi.NurEventTagTrackingData;
import com.nordicid.nurapi.NurEventTraceTag;
import com.nordicid.nurapi.NurEventTriggeredRead;

/**
 * A listener that ignores all events of the reader and its accessories. A subclass overrides only the events that
 * it needs.
 *
 * <p>The interfaces of NurApi have no default methods, so without this class every listener would need
 * all of them. You can copy it into your own application.
 *
 * <p>NurApi calls these methods one at a time from a thread of its own. The next event waits until
 * the method returns, so return quickly.
 */
public class ReaderEvents implements NurApiListener, AccBarcodeResultListener, AccSensorEventListener {
    /**
     * Tells if a trigger has been pressed, a pin has gone on or a sensor has detected something. Otherwise, the
     * opposite has happened.
     */
    public static boolean isOn(NurEventIOChange event) {
        return event.direction == 1;
    }

    /** Tells the events of the trigger of a handheld reader from those of the GPIO pins and the sensors. */
    public static boolean isTriggerEvent(NurEventIOChange event) {
        return !event.sensor && event.source == AccessoryExtension.TRIGGER_SOURCE;
    }

    /** Tells the events of the GPIO pins from others. The source is the number of the pin, where 0 is GPIO 1. */
    public static boolean isGpioEvent(NurEventIOChange event) {
        return !event.sensor && event.source < NurApi.MAX_GPIO;
    }

    @Override public void logEvent(int level, String text) { }
    @Override public void connectedEvent() { }
    @Override public void disconnectedEvent() { }
    @Override public void bootEvent(String event) { }
    @Override public void inventoryStreamEvent(NurEventInventory event) { }
    @Override public void inventoryExtendedStreamEvent(NurEventInventory event) { }
    @Override public void IOChangeEvent(NurEventIOChange event) { }
    @Override public void traceTagEvent(NurEventTraceTag event) { }
    @Override public void triggeredReadEvent(NurEventTriggeredRead event) { }
    @Override public void frequencyHopEvent(NurEventFrequencyHop event) { }
    @Override public void debugMessageEvent(String event) { }
    @Override public void programmingProgressEvent(NurEventProgrammingProgress event) { }
    @Override public void deviceSearchEvent(NurEventDeviceInfo event) { }
    @Override public void nxpEasAlarmEvent(NurEventNxpAlarm event) { }
    @Override public void epcEnumEvent(NurEventEpcEnum event) { }
    @Override public void autotuneEvent(NurEventAutotune event) { }
    @Override public void tagTrackingScanEvent(NurEventTagTrackingData event) { }
    @Override public void tagTrackingChangeEvent(NurEventTagTrackingChange event) { }

    // NurApi never calls these two any more, but a listener must still have them.
    @Deprecated @Override public void clientConnectedEvent(NurEventClientInfo event) { }
    @Deprecated @Override public void clientDisconnectedEvent(NurEventClientInfo event) { }

    @Override public void onBarcodeResult(AccBarcodeResult result) { }
    @Override public void onSensorChanged(AccSensorChanged event) { }
    @Override public void onRangeData(AccSensorRangeData event) { }
}
