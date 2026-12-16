package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiTransport;
import com.nordicid.nurapi.transport.ble.NurApiBleTransport;
import com.nordicid.nurapi.transport.serial.NurApiSerialTransport;
import com.nordicid.nurapi.transport.tcp.NurApiSocketTransport;

import java.net.URI;
import java.util.Locale;

/**
 * The address of a reader, and the NurApi transport that belongs to it.
 *
 * @param kind how the reader is connected
 * @param text the address in the form that {@link #parse} accepts, such as {@code tcp://192.168.1.110:4333}
 */
public record ReaderAddress(Kind kind, String text) {
    private static final int DEFAULT_TCP_PORT = 4333;
    private static final String TCP_PREFIX = "tcp://";
    private static final String BLE_PREFIX = "ble://";

    /** The ways to connect a reader. Each has a NurApi transport library of its own. */
    public enum Kind {
        NETWORK("Network"),
        SERIAL("USB or serial port"),
        BLUETOOTH("Bluetooth LE");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        /** The name for the user. */
        public String label() {
            return label;
        }
    }

    /**
     * Reads an address that a user has typed.
     *
     * @throws IllegalArgumentException if the address is not valid. The message is for the user.
     */
    public static ReaderAddress parse(String input) {
        String text = input.trim();
        String lowerCase = text.toLowerCase(Locale.ROOT);
        if (lowerCase.startsWith(TCP_PREFIX)) {
            return parseNetwork(text);
        }
        if (lowerCase.matches(BLE_PREFIX + "([0-9a-f]{2}:){5}[0-9a-f]{2}")) {
            return bluetooth(text.substring(BLE_PREFIX.length()).toUpperCase(Locale.ROOT));
        }
        if (lowerCase.matches("com\\d+")) {
            return serial(text.toUpperCase(Locale.ROOT));
        }
        if (text.matches("/dev/\\S+")) {
            return serial(text);
        }
        throw new IllegalArgumentException("Not a reader address. Use a form such as tcp://192.168.1.110, COM7,"
                + " /dev/ttyACM0 or ble://00:11:22:33:44:55.");
    }

    static ReaderAddress network(String host, int port) {
        return new ReaderAddress(Kind.NETWORK, TCP_PREFIX + host + ":" + port);
    }

    static ReaderAddress serial(String port) {
        return new ReaderAddress(Kind.SERIAL, port);
    }

    static ReaderAddress bluetooth(String address) {
        return new ReaderAddress(Kind.BLUETOOTH, BLE_PREFIX + address);
    }

    private static ReaderAddress parseNetwork(String text) {
        URI uri;
        try {
            uri = URI.create(text);
        } catch (IllegalArgumentException e) {
            throw notANetworkAddress();
        }
        int port = uri.getPort() == -1 ? DEFAULT_TCP_PORT : uri.getPort();
        if (uri.getHost() == null || port < 1 || port > 65535) {
            throw notANetworkAddress();
        }
        return network(uri.getHost(), port);
    }

    private static IllegalArgumentException notANetworkAddress() {
        return new IllegalArgumentException("Not a network address. Use the form tcp://192.168.1.110, or"
                + " tcp://192.168.1.110:4333 with the port.");
    }

    /** Creates the transport. It does not connect yet. */
    NurApiTransport createTransport() {
        return switch (kind) {
            case NETWORK -> {
                URI uri = URI.create(text);
                yield new NurApiSocketTransport(uri.getHost(), uri.getPort());
            }
            // A serial port needs the speed that is set in the module. On USB it does not matter.
            case SERIAL -> new NurApiSerialTransport(text, NurApi.DEFAULT_BAUDRATE);
            case BLUETOOTH -> new NurApiBleTransport(text.substring(BLE_PREFIX.length()));
        };
    }

    @Override
    public String toString() {
        return text;
    }
}
