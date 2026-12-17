package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurEthConfig;

import java.util.List;

/**
 * Finds the readers in the local network and shows their addresses.
 *
 * <p>This does not find readers on USB. The other samples do that when they get no address.
 *
 * <p>What you need: a network reader in the same network as this computer. A search does not go through
 * routers, and a firewall on this computer can block the answers. One search can miss a reader, especially on
 * Wi-Fi, so run it again if one is missing.
 *
 * <p>Run it. It has no arguments:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=DeviceSearch
 * </pre>
 *
 * <p>Reference: <a href="https://nordicid.github.io/nur_nurapi_java/">NurApi documentation</a>,
 * {@link NurApi#queryEthDevices()}
 */
public class DeviceSearch {
    public static void main(String[] args) {
        // The search does not use a reader, so NurApi needs no transport and no connection here.
        NurApi api = new NurApi();
        try {
            System.out.println("Searching for readers. This takes some seconds.");
            List<NurEthConfig> readers = api.queryEthDevices();
            System.out.println("Readers found: " + readers.size());
            if (readers.isEmpty()) {
                System.out.println("Try again, because a search can miss a reader. Check also that it is in the"
                        + " same network, and the firewall of this computer.");
            }
            for (NurEthConfig reader : readers) {
                showReader(reader);
            }
        } catch (Exception e) {
            System.out.println("Search failed: " + e);
        } finally {
            api.dispose(); // NurApi has threads even without a connection
        }
    }

    private static void showReader(NurEthConfig reader) {
        System.out.println(reader.title);
        if (reader.hostMode == NurEthConfig.HOST_MODE_CLIENT) {
            // The reader opens the connection itself, to a server that is set in the reader.
            System.out.println("  Address " + reader.ip + ", in client mode. It connects to " + reader.hostip + ":"
                    + reader.hostPort + ", and the samples cannot connect to it.");
        } else if (reader.serverPort == 0) {
            System.out.println("  Address " + reader.ip + ". It does not accept connections from NurApi.");
        } else {
            // In this form the address works as the argument of the other samples.
            System.out.println("  tcp://" + reader.ip + ":" + reader.serverPort);
        }
    }
}
