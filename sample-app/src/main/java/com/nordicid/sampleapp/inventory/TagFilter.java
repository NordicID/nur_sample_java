package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurInventoryExtendedFilter;
import com.nordicid.sampleapp.tag.MemoryBank;

import java.util.Comparator;
import java.util.List;

/**
 * Limits the inventory to some of the tags, by the content of their memory.
 *
 * @param address where the mask starts in the bank, in bits. The EPC itself starts at {@link #EPC_START}.
 * @param mask    the content to compare with, as hexadecimal digits
 */
public record TagFilter(Mode mode, MemoryBank bank, int address, String mask) {
    /** The EPC bank has the CRC and the PC before the EPC. */
    public static final int EPC_START = 32;

    private static final int BITS_PER_DIGIT = 4;
    private static final int MAX_MASK_DIGITS = 255 / BITS_PER_DIGIT;

    /** What happens to the tags that match. If there are several filters to include, a tag needs to match one. */
    public enum Mode {
        INCLUDE("Include"),
        EXCLUDE("Exclude");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** @throws IllegalArgumentException if a value is not valid. The message is for the user. */
    public TagFilter {
        if (!mask.matches("[0-9A-Fa-f]{1," + MAX_MASK_DIGITS + "}")) {
            throw new IllegalArgumentException("The mask of a filter must have 1 to " + MAX_MASK_DIGITS
                    + " hexadecimal digits.");
        }
        if (address < 0) {
            throw new IllegalArgumentException("The address of a filter must not be negative.");
        }
    }

    /**
     * Converts the filters for the reader. The reader sends them to the tags one after another, and each can set or
     * remove the SL flag of a tag. After that, only the tags with the flag take part in the inventory.
     */
    static NurInventoryExtendedFilter[] toNurFilters(List<TagFilter> filters) {
        // First the tags to include, because a later filter overrides an earlier one.
        List<TagFilter> sorted = filters.stream().sorted(Comparator.comparing(TagFilter::mode)).toList();
        NurInventoryExtendedFilter[] result = new NurInventoryExtendedFilter[sorted.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = sorted.get(i).toNurFilter(i == 0);
        }
        return result;
    }

    /** @param first the first filter must also set the flag of the tags that do not match, which can be old */
    private NurInventoryExtendedFilter toNurFilter(boolean first) {
        NurInventoryExtendedFilter filter = new NurInventoryExtendedFilter();
        filter.targetSession = NurApi.SESSION_SL;
        if (mode == Mode.INCLUDE) {
            filter.action = first ? NurApi.FILTER_ACTION_0 : NurApi.FILTER_ACTION_1;
        } else {
            filter.action = first ? NurApi.FILTER_ACTION_4 : NurApi.FILTER_ACTION_5;
        }
        filter.bank = bank.number();
        filter.address = address;
        filter.maskBitLength = mask.length() * BITS_PER_DIGIT;
        filter.maskdata = toBytes(mask);
        return filter;
    }

    private static byte[] toBytes(String digits) {
        byte[] bytes = new byte[(digits.length() + 1) / 2];
        for (int i = 0; i < digits.length(); i++) {
            int shift = i % 2 == 0 ? BITS_PER_DIGIT : 0;
            bytes[i / 2] |= (byte) (Character.digit(digits.charAt(i), 16) << shift);
        }
        return bytes;
    }
}
