package com.nordicid.sampleapp.reader;

import com.nordicid.sampleapp.reader.ReaderStatus.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests what the session does without a reader. */
class ReaderSessionTest {
    private final ReaderSession session = new ReaderSession();

    @AfterEach
    void closeSession() {
        session.close();
    }

    @Test
    void commandFailsWithoutReader() {
        Exception e = assertThrows(ExecutionException.class,
                () -> session.run(api -> api.ping()).get(5, TimeUnit.SECONDS));
        assertInstanceOf(IllegalStateException.class, e.getCause());
    }

    @Test
    void commandFailsWhenClosed() {
        session.close();
        Exception e = assertThrows(ExecutionException.class,
                () -> session.run(api -> api.ping()).get(5, TimeUnit.SECONDS));
        assertInstanceOf(IllegalStateException.class, e.getCause());
    }

    @Test
    void tellsWhyConnectingFailed() throws Exception {
        BlockingQueue<ReaderStatus> statuses = new LinkedBlockingQueue<>();
        session.addStatusListener(statuses::add);
        ReaderAddress address = closedPort();

        session.connect(address);

        assertEquals(new ReaderStatus(State.CONNECTING, address, null, null), statuses.poll(5, TimeUnit.SECONDS));
        ReaderStatus failed = statuses.poll(15, TimeUnit.SECONDS);
        assertNotNull(failed);
        assertEquals(State.DISCONNECTED, failed.state());
        assertTrue(failed.problem().contains(address.text().substring("tcp://".length())), failed.problem());
    }

    @Test
    void disconnectingIsNotAProblem() throws Exception {
        BlockingQueue<ReaderStatus> statuses = new LinkedBlockingQueue<>();
        session.addStatusListener(statuses::add);

        session.disconnect();

        ReaderStatus status = statuses.poll(5, TimeUnit.SECONDS);
        assertNotNull(status);
        assertNull(status.problem());
    }

    private static ReaderAddress closedPort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return ReaderAddress.network("127.0.0.1", socket.getLocalPort());
        }
    }
}
