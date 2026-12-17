package com.nordicid.sampleapp.tag;

import com.nordicid.sampleapp.tag.TagSelector.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagSelectorTest {
    private static final TagId WITH_SERIAL = tag("11223344", "E28011B02000000000000001000000000A00");
    private static final TagId WITHOUT_SERIAL = tag("11223344", "E20011B0");

    @Test
    void usesTheSafestWayByDefault() {
        assertEquals(Kind.TID, TagSelector.defaultFor(WITH_SERIAL).kind());
        assertEquals(Kind.EPC, TagSelector.defaultFor(WITHOUT_SERIAL).kind());
    }

    @Test
    void selectsByTheTidUpToTheSerialNumber() {
        check(MemoryBank.TID, 0, 96, "E28011B02000000000000001", selector(Kind.TID).selectionFor(WITH_SERIAL));
        assertThrows(IllegalArgumentException.class, () -> selector(Kind.TID).selectionFor(WITHOUT_SERIAL));
    }

    @Test
    void selectsByThePcAndTheEpc() {
        check(MemoryBank.EPC, 16, 48, "100011223344", selector(Kind.EPC).selectionFor(WITH_SERIAL));
    }

    @Test
    void cutsALongEpc() {
        assertEquals(248, selector(Kind.EPC).selectionFor(tag("1122".repeat(31), "E20011B0")).bits());
    }

    @Test
    void selectsByACustomMask() {
        check(MemoryBank.USER, 8, 12, "ABC0",
                new TagSelector(Kind.CUSTOM, MemoryBank.USER, 8, " abc ").selectionFor(WITH_SERIAL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0x12", "E2 80", "XY"})
    void rejectsAWrongMask(String mask) {
        TagSelector selector = new TagSelector(Kind.CUSTOM, MemoryBank.TID, 0, mask);
        assertThrows(IllegalArgumentException.class, () -> selector.selectionFor(WITH_SERIAL));
    }

    @Test
    void knowsWhatANewEpcChanges() {
        assertFalse(selector(Kind.TID).dependsOnEpc());
        assertTrue(selector(Kind.EPC).dependsOnEpc());
        assertTrue(new TagSelector(Kind.CUSTOM, MemoryBank.EPC, 32, "11").dependsOnEpc());
        assertFalse(new TagSelector(Kind.CUSTOM, MemoryBank.TID, 0, "E2").dependsOnEpc());
    }

    private static TagSelector selector(Kind kind) {
        return new TagSelector(kind, null, 0, null);
    }

    private static TagId tag(String epc, String tid) {
        return new TagId(bytes("1000"), bytes(epc), bytes(tid));
    }

    private static void check(MemoryBank bank, int startBit, int bits, String mask, TagSelection selection) {
        assertEquals(bank, selection.bank());
        assertEquals(startBit, selection.startBit());
        assertEquals(bits, selection.bits());
        assertArrayEquals(bytes(mask), selection.mask());
    }

    private static byte[] bytes(String digits) {
        return HexFormat.of().parseHex(digits);
    }
}
