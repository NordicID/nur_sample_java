package com.nordicid.samples.common;

import com.nordicid.nurapi.NurApiListener;
import com.nordicid.nurapi.NurEventAutotune;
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
 * A listener that ignores all events. The samples override only the events they need.
 *
 * <p>{@link NurApiListener} has no default methods, so without this class every sample would need
 * all 20 of them. You can copy it into your own application.
 *
 * <p>NurApi calls these methods one at a time from a thread of its own. The next event waits until
 * the method returns, so return quickly.
 */
public class ReaderEvents implements NurApiListener {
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

    // NurApi never calls these two any more, but a listener must still have them. The event has its full name here,
    // because Java 8 would warn about an import of a deprecated class.
    @Deprecated @Override public void clientConnectedEvent(com.nordicid.nurapi.NurEventClientInfo event) { }
    @Deprecated @Override public void clientDisconnectedEvent(com.nordicid.nurapi.NurEventClientInfo event) { }
}
