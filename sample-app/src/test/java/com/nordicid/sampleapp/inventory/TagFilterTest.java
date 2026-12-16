package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurInventoryExtendedFilter;
import com.nordicid.sampleapp.inventory.TagFilter.Mode;
import com.nordicid.sampleapp.tag.MemoryBank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TagFilterTest {
    private static final TagFilter INCLUDE = 
            new TagFilter(Mode.INCLUDE, MemoryBank.EPC, MemoryBank.EPC_START_BITS, "E280");
    private static final TagFilter EXCLUDE = new TagFilter(Mode.EXCLUDE, MemoryBank.TID, 0, "e2801");

    @Test
    void includesBeforeItExcludes() {
        assertArrayEquals(
                new int[] {NurApi.FILTER_ACTION_0, NurApi.FILTER_ACTION_1, NurApi.FILTER_ACTION_5},
                actions(EXCLUDE, INCLUDE, INCLUDE));
    }

    @Test
    void excludesFromAllTags() {
        assertArrayEquals(new int[] {NurApi.FILTER_ACTION_4, NurApi.FILTER_ACTION_5}, actions(EXCLUDE, EXCLUDE));
    }

    @Test
    void convertsTheMask() {
        NurInventoryExtendedFilter filter = TagFilter.toNurFilters(List.of(EXCLUDE))[0];
        assertEquals(NurApi.BANK_TID, filter.bank);
        assertEquals(20, filter.maskBitLength);
        assertArrayEquals(new byte[] {(byte) 0xE2, (byte) 0x80, 0x10}, filter.maskdata);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "E28G", "E2 80", "0x12"})
    void rejectsAWrongMask(String mask) {
        assertThrows(IllegalArgumentException.class, () -> new TagFilter(Mode.INCLUDE, MemoryBank.EPC, 32, mask));
    }

    private static int[] actions(TagFilter... filters) {
        return Arrays.stream(TagFilter.toNurFilters(List.of(filters))).mapToInt(filter -> filter.action).toArray();
    }
}
