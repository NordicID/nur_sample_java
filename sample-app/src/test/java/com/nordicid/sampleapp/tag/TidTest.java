package com.nordicid.sampleapp.tag;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TidTest {
    @ParameterizedTest(name = "{2}")
    @CsvSource({
        "E28011B02000000000000001,             12, serial number of 48 bits",
        "E28011B02000000000000001000000000A00, 12, other data after it",
        "E28011B04000000000000000000000000001, 14, serial number of 64 bits",
        "E28011B00000000000000001,              0, extended but without a serial number",
        "E20011B02000000000000001,              0, only the type",
        "E28011B0,                              0, short",
        "112233445566778899AABBCC,              0, no TID",
    })
    void findsTheSerialNumber(String tid, int length, String description) {
        byte[] bytes = HexFormat.of().parseHex(tid);
        assertEquals(length, Tid.lengthWithSerialNumber(bytes));
        assertEquals(length > 0, Tid.hasSerialNumber(bytes, 0));
    }
}
