package com.nordicid.sampleapp.tag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TagInputTest {
    @ParameterizedTest
    @CsvSource({"'', 0", "0, 0", "1234, 1234", "' 0x12AB ', 4779", "0XFFFFFFFF, -1", "4294967295, -1"})
    void readsAPassword(String text, int password) {
        assertEquals(password, TagInput.parsePassword(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"12AB", "0x", "0x123456789", "4294967296", "-1", "secret"})
    void rejectsAWrongPassword(String text) {
        assertThrows(IllegalArgumentException.class, () -> TagInput.parsePassword(text));
    }

    @Test
    void readsAnEpc() {
        assertArrayEquals(new byte[] {0x11, 0x22, (byte) 0xAB, (byte) 0xCD}, TagInput.parseEpc(" 1122 abCD "));
        assertEquals(62, TagInput.parseEpc("1122".repeat(31)).length);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "112", "112233", "11223G44", "0x1122"})
    void rejectsAWrongEpc(String text) {
        assertThrows(IllegalArgumentException.class, () -> TagInput.parseEpc(text));
    }

    @Test
    void rejectsATooLongEpc() {
        assertThrows(IllegalArgumentException.class, () -> TagInput.parseEpc("1122".repeat(32)));
    }
}
