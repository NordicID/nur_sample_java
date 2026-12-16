package com.nordicid.sampleapp.reader;

/**
 * The state of the connection at one moment.
 *
 * @param state   the state
 * @param address the reader that is or was connected, or null if none has been selected yet
 * @param problem why there is no connection, in words for the user, or null if nothing is wrong
 */
public record ReaderStatus(State state, ReaderAddress address, String problem) {
    public enum State { DISCONNECTED, CONNECTING, CONNECTED }

    /** The status before anything has been connected. */
    public static final ReaderStatus NOT_CONNECTED = new ReaderStatus(State.DISCONNECTED, null, null);

    public boolean isConnected() {
        return state == State.CONNECTED;
    }
}
