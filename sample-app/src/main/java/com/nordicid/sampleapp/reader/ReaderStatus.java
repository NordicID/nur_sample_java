package com.nordicid.sampleapp.reader;

/**
 * The state of the connection at one moment.
 *
 * @param state   the state
 * @param address the reader that is or was connected, or null if none has been selected yet
 * @param details what the reader is and has, or null if it is not connected
 * @param problem why there is no connection, in words for the user, or null if nothing is wrong
 */
public record ReaderStatus(State state, ReaderAddress address, ReaderDetails details, String problem) {
    public enum State {
        DISCONNECTED("Disconnected"),
        CONNECTING("Connecting…"),
        CONNECTED("Connected"),
        RECONNECTING("Reconnecting…");

        private final String label;

        State(String label) {
            this.label = label;
        }

        /** The state in words for the user. */
        public String label() {
            return label;
        }
    }

    /** The status before anything has been connected. */
    public static final ReaderStatus NOT_CONNECTED = new ReaderStatus(State.DISCONNECTED, null, null, null);

    public boolean isConnected() {
        return state == State.CONNECTED;
    }
}
