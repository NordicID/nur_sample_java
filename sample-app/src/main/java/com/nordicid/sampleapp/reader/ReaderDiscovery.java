package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurEthConfig;
import com.nordicid.nurapi.transport.ble.NurApiBleTransport;
import com.nordicid.nurapi.transport.serial.NurApiSerialTransport;
import com.nordicid.sampleapp.reader.ReaderAddress.Kind;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Finds the readers that this computer can connect to. A search needs no connection. */
public final class ReaderDiscovery {
    /** Long enough to find most readers. */
    private static final int BLUETOOTH_SEARCH_MS = 5000;

    /**
     * A reader that was found.
     *
     * @param address the address, or null if the reader does not accept connections
     */
    public record FoundReader(String name, ReaderAddress address) {
    }

    private ReaderDiscovery() {
    }

    /** The kinds of connection that work on this computer. */
    public static Set<Kind> availableKinds() {
        // The Bluetooth LE library is for Windows 11 on x64. This does not tell Windows 10 from it.
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        boolean x64 = System.getProperty("os.arch").equals("amd64");
        return windows && x64 ? EnumSet.allOf(Kind.class) : EnumSet.of(Kind.NETWORK, Kind.SERIAL);
    }

    /**
     * Searches for readers with one kind of connection. The searches take some seconds and do not depend on each
     * other, so an application can start all of them and show the readers of each one when it ends.
     *
     * @return the readers. It fails if the search is not possible, for example because Bluetooth is off.
     */
    public static CompletableFuture<List<FoundReader>> search(Kind kind) {
        CompletableFuture<List<FoundReader>> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                result.complete(switch (kind) {
                    case NETWORK -> searchNetwork();
                    case SERIAL -> searchSerialPorts();
                    case BLUETOOTH -> searchBluetooth();
                });
            } catch (Exception | LinkageError e) { // LinkageError: the native code of a transport is missing
                result.completeExceptionally(e);
            }
        }, "search " + kind);
        thread.setDaemon(true); // closing the window does not wait for a search
        thread.start();
        return result;
    }

    private static List<FoundReader> searchNetwork() throws Exception {
        NurApi api = new NurApi(); // not connected, so it needs no transport
        try {
            return api.queryEthDevices().stream().map(ReaderDiscovery::networkReader).distinct().toList();
        } finally {
            api.dispose();
        }
    }

    private static FoundReader networkReader(NurEthConfig reader) {
        // In client mode the reader opens the connection itself, to a server that is set in the reader. A device
        // without a port has no server for NurApi.
        boolean connectable = reader.hostMode != NurEthConfig.HOST_MODE_CLIENT && reader.serverPort != 0;
        return new FoundReader(reader.title, connectable ? ReaderAddress.network(reader.ip, reader.serverPort) : null);
    }

    /**
     * Finds the readers by the description of the port, such as "NUR Module (COM7)". This works only for USB. The
     * description of a real serial port does not tell what is connected to it.
     */
    private static List<FoundReader> searchSerialPorts() {
        return NurApiSerialTransport.enumeratePortsFriendly().entrySet().stream()
                .filter(port -> port.getValue().contains("NUR"))
                // macOS lists each port twice, as cu and tty. Only cu opens without waiting for a carrier signal.
                .filter(port -> !port.getKey().startsWith("/dev/tty."))
                .map(port -> new FoundReader(port.getValue(), ReaderAddress.serial(port.getKey())))
                .toList();
    }

    private static List<FoundReader> searchBluetooth() throws Exception {
        return NurApiBleTransport.scan(BLUETOOTH_SEARCH_MS).stream()
                .map(reader -> new FoundReader(reader.getName(), ReaderAddress.bluetooth(reader.getAddress())))
                .toList();
    }
}
