package com.nordicid.sampleapp.reader;

import com.nordicid.sampleapp.reader.ReaderAddress.Kind;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReaderAddressTest {
    @ParameterizedTest
    @CsvSource({
        "tcp://192.168.1.110,          NETWORK,   tcp://192.168.1.110:4333",
        "tcp://192.168.1.110:5000,     NETWORK,   tcp://192.168.1.110:5000",
        "TCP://reader.local/,          NETWORK,   tcp://reader.local:4333",
        "tcp://[fe80::1]:4333,         NETWORK,   tcp://[fe80::1]:4333",
        "COM7,                         SERIAL,    COM7",
        "com12,                        SERIAL,    COM12",
        "/dev/ttyACM0,                 SERIAL,    /dev/ttyACM0",
        "/dev/cu.usbmodem1,            SERIAL,    /dev/cu.usbmodem1",
        "ble://00:11:22:aa:bb:cc,      BLUETOOTH, ble://00:11:22:AA:BB:CC",
    })
    void acceptsEachForm(String input, Kind kind, String text) {
        assertEquals(new ReaderAddress(kind, text), ReaderAddress.parse("  " + input + " "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "192.168.1.110", "COM", "/dev/", "/dev/tty ACM0", "ble://00:11:22", "ble://"})
    void explainsTheForms(String input) {
        Exception e = assertThrows(IllegalArgumentException.class, () -> ReaderAddress.parse(input));
        assertEquals("Not a reader address", e.getMessage().split("\\.")[0]);
    }

    @ParameterizedTest
    @ValueSource(strings = {"tcp://", "tcp://:4333", "tcp://a b", "tcp://reader:port",
        "tcp://reader:0", "tcp://reader:65536"})
    void explainsTheNetworkForm(String input) {
        Exception e = assertThrows(IllegalArgumentException.class, () -> ReaderAddress.parse(input));
        assertEquals("Not a network address", e.getMessage().split("\\.")[0]);
    }
}
