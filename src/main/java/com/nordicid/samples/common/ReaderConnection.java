package com.nordicid.samples.common;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiListener;
import com.nordicid.nurapi.NurApiTransport;
import com.nordicid.nurapi.transport.serial.NurApiSerialTransport;
import com.nordicid.nurapi.transport.tcp.NurApiSocketTransport;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Connects the samples to the reader that is given on the command line, or to a reader on USB.
 *
 * <p>The reader is one of these, anywhere among the arguments:
 * <ul>
 * <li>{@code tcp://192.168.1.110} or {@code tcp://192.168.1.110:4333}: a network reader
 * <li>{@code COM7}: a USB or serial port on Windows
 * <li>{@code /dev/ttyACM0}: a USB or serial port on Linux. On macOS the name starts with {@code /dev/cu.}
 * </ul>
 *
 * <p>An application that knows its reader needs only a few lines of this, see {@link #open}.
 */
public final class ReaderConnection {
    private static final int DEFAULT_TCP_PORT = 4333;
    private static final String READER_HELP =
            "Give the reader as an argument, such as COM7, /dev/ttyACM0 or tcp://192.168.1.110";

    private ReaderConnection() {
    }

    /** Connects to the reader, for samples that have no other arguments. */
    public static NurApi open(String[] args, NurApiListener listener) {
        return open(args, listener, 0);
    }

    /**
     * Connects to the reader.
     *
     * @param args         the command line of the sample
     * @param listener     gets the events of the reader, also those that come while connecting
     * @param ownArguments how many arguments the sample can have besides the reader
     * @return the connected reader, or null if connecting failed. The reason is then already printed.
     *         Call {@link NurApi#dispose()} when you are done with it.
     */
    public static NurApi open(String[] args, NurApiListener listener, int ownArguments) {
        // Do not ignore an argument. With a mistyped address, the sample would use the reader on USB instead.
        List<String> others = withoutReader(args);
        if (others.size() > ownArguments) {
            System.out.println("Unknown argument: " + others.get(ownArguments));
            System.out.println(READER_HELP);
            return null;
        }
        if (args.length - others.size() > 1) {
            System.out.println("Give only one reader.");
            return null;
        }

        String reader = findReaderArgument(args);
        if (reader == null) {
            reader = findUsbReader();
        }
        if (reader == null) {
            return null;
        }

        NurApiTransport transport;
        try {
            transport = createTransport(reader);
        } catch (IllegalArgumentException e) {
            System.out.println("Not a valid reader address: " + reader);
            return null;
        }

        System.out.println("Connecting to " + reader);
        NurApi api = new NurApi(transport);
        api.setListener(listener); // before connect(), or the first events are lost
        try {
            // api.connect() would do this too, but it does not tell why the transport failed.
            transport.connect();
            api.connect();
            return api;
        } catch (Exception e) {
            api.dispose(); // ends the threads of NurApi, which would keep the program running
            System.out.println(explainFailure(e));
            return null;
        }
    }

    /** Returns the arguments without the reader, for samples that have arguments of their own. */
    public static List<String> withoutReader(String[] args) {
        List<String> others = new ArrayList<>();
        for (String arg : args) {
            if (!isReader(arg)) {
                others.add(arg);
            }
        }
        return others;
    }

    private static String findReaderArgument(String[] args) {
        for (String arg : args) {
            if (isReader(arg)) {
                return arg;
            }
        }
        return null;
    }

    /** None of these forms can be an EPC, which has only hexadecimal digits. */
    private static boolean isReader(String arg) {
        return isTcp(arg) || arg.matches("(?i)COM\\d+") || arg.startsWith("/dev/");
    }

    private static boolean isTcp(String reader) {
        return reader.matches("(?i)tcp://.*");
    }

    private static NurApiTransport createTransport(String reader) {
        if (!isTcp(reader)) {
            // A serial port needs the speed that is set in the module. On USB it does not matter.
            return new NurApiSerialTransport(reader, NurApi.DEFAULT_BAUDRATE);
        }
        URI address = URI.create(reader);
        if (address.getHost() == null) {
            throw new IllegalArgumentException("No host name in " + reader);
        }
        int port = address.getPort() == -1 ? DEFAULT_TCP_PORT : address.getPort();
        return new NurApiSocketTransport(address.getHost(), port);
    }

    /**
     * Finds the reader by the description of its port, such as "NUR Module (COM7)". This works only for
     * USB. The description of a real serial port does not tell what is connected to it.
     */
    private static String findUsbReader() {
        Map<String, String> ports = NurApiSerialTransport.enumeratePortsFriendly();
        List<String> readers = new ArrayList<>();
        for (Map.Entry<String, String> port : ports.entrySet()) {
            // macOS lists each port twice, as cu and tty. Only cu opens without waiting for a carrier signal.
            boolean duplicate = port.getKey().startsWith("/dev/tty.");
            if (!duplicate && port.getValue().contains("NUR")) {
                readers.add(port.getKey());
            }
        }
        if (readers.size() == 1) {
            return readers.get(0);
        }

        System.out.println(readers.isEmpty() ? "No reader found on USB." : "There are several readers on USB.");
        System.out.println(READER_HELP);
        System.out.println(ports.isEmpty() ? "This computer has no serial ports." : "Serial ports of this computer:");
        for (Map.Entry<String, String> port : ports.entrySet()) {
            System.out.println("  " + port.getKey() + "  " + port.getValue());
        }
        return null;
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
