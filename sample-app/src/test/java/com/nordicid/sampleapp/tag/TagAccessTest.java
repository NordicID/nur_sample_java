package com.nordicid.sampleapp.tag;

import org.junit.jupiter.api.Test;

import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagAccessTest {
    @Test
    void setsTheLengthInThePcAndKeepsTheOtherBits() {
        assertArrayEquals(bytes("1534" + "11223344"), TagAccess.withPc(bytes("3534"), bytes("11223344")));
        assertArrayEquals(bytes("4000" + "1122".repeat(8)), TagAccess.withPc(bytes("3000"), bytes("1122".repeat(8))));
    }

    @Test
    void comparesTheEpcAndItsLength() {
        assertTrue(TagAccess.hasEpc(bytes("1000" + "11223344"), bytes("11223344")));
        assertTrue(TagAccess.hasEpc(bytes("1734" + "11223344"), bytes("11223344")));
        assertFalse(TagAccess.hasEpc(bytes("1000" + "11223355"), bytes("11223344")));
        assertFalse(TagAccess.hasEpc(bytes("3000" + "11223344"), bytes("11223344")));
    }

    @Test
    void findsTheChangedWords() {
        byte[] before = new byte[20];
        byte[] after = before.clone();
        assertEquals(List.of(), WordRange.changes(before, after, 4));

        after[1] = 1;  // word 0
        after[6] = 1;  // word 3
        after[9] = 1;  // word 4
        after[19] = 1; // word 9
        assertEquals(List.of(new WordRange(0, 1), new WordRange(3, 2), new WordRange(9, 1)),
                WordRange.changes(before, after, 4));
    }

    @Test
    void splitsLongChanges() {
        assertEquals(List.of(new WordRange(0, 4), new WordRange(4, 4), new WordRange(8, 2)),
                WordRange.changes(new byte[20], bytes("11".repeat(20)), 4));
    }

    private static byte[] bytes(String digits) {
        return HexFormat.of().parseHex(digits);
    }
}
