package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespReaderInfo;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

/**
 * Connects to a reader, shows what it is, and connects again when the connection is lost.
 *
 * <p>What you need: a reader on USB, on a serial port or in the network.
 *
 * <p>Run it:
 * <pre>
 * gradlew run --console=plain -Psample=Connection
 * gradlew run --console=plain -Psample=Connection --args="tcp://192.168.1.110"
 * </pre>
 * Without an argument it uses the reader on USB. {@link ReaderConnection} has the other ways to
 * select a reader, and the code that creates the connection.
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#connecting-to-a-reader">
 * Connecting to a reader</a>
 */
public class Connection {
    public static void main(String[] args) throws Exception {
        NurApi api = ReaderConnection.open(args, new ReaderEvents() {
            @Override
            public void connectedEvent() {
                System.out.println("Connected");
            }

            @Override
            public void disconnectedEvent() {
                System.out.println("Disconnected");
            }
        });
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            printReader(api);
            System.out.println("Unplug the reader and plug it in again to see it reconnect. Press Enter to stop.");
            keepConnected(api);
        } finally {
            // Disconnects and ends the threads of NurApi. Without this the program would never end.
            api.dispose();
        }
    }

    private static void printReader(NurApi api) throws Exception {
        NurRespReaderInfo info = api.getReaderInfo();
        System.out.println("Reader:   " + info.name);
        System.out.println("Serial:   " + info.serial);
        System.out.println("Firmware: " + info.swVersion);
        System.out.println("NurApi:   " + api.getFileVersion());
    }

    /** Checks the connection once a second until the user presses Enter. */
    private static void keepConnected(NurApi api) throws Exception {
        while (System.in.available() == 0) {
            try {
                if (!api.isConnected()) {
                    api.disconnect(); // ends the threads of the lost connection, needed before connect()
                    api.connect();
                }
                // isConnected() does not notice a network that has stopped working. Only a command does.
                api.ping();
            } catch (Exception e) {
                System.out.println("No connection, trying again: " + e); // a timeout has no message
                api.disconnect(); // so that the next round connects again, also after a failed ping
            }
            Thread.sleep(1000);
        }
    }
}
