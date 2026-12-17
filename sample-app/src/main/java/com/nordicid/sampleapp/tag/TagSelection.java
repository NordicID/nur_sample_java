package com.nordicid.sampleapp.tag;

import java.util.Arrays;
import java.util.HexFormat;

/**
 * The part of the memory by which the reader selects a tag, which is also called singulation. The tags whose memory
 * matches the mask take part in the command.
 *
 * @param startBit where the mask starts in the bank
 * @param bits     the length of the mask
 */
record TagSelection(MemoryBank bank, int startBit, int bits, byte[] mask) {
    /** The reader compares at most 255 bits. */
    private static final int MAX_BITS = 255;

    private static final int BITS_PER_DIGIT = 4;
    private static final int PC_START_BIT = 16;

    /** Selects by a part of the memory that is known as bytes. What does not fit in the mask is left out. */
    private static TagSelection of(MemoryBank bank, int startBit, byte[] content) {
        int bytes = Math.min(content.length, MAX_BITS / 8);
        return new TagSelection(bank, startBit, bytes * 8, Arrays.copyOf(content, bytes));
    }

    static TagSelection byEpc(byte[] epc) {
        return of(MemoryBank.EPC, MemoryBank.EPC_START_BITS, epc);
    }

    /** With the length in the PC, a longer EPC with the same start does not match. */
    static TagSelection byPcAndEpc(byte[] pcAndEpc) {
        return of(MemoryBank.EPC, PC_START_BIT, pcAndEpc);
    }

    /** Selects by the TID up to the end of its serial number. What follows does not make it more unique. */
    static TagSelection byTid(byte[] tid) {
        return of(MemoryBank.TID, 0, Arrays.copyOf(tid, Tid.lengthWithSerialNumber(tid)));
    }

    /**
     * Selects by a mask that a user has typed.
     *
     * @throws IllegalArgumentException if a value is not valid. The message is for the user.
     */
    static TagSelection byMask(MemoryBank bank, int startBit, String mask) {
        String digits = mask.trim();
        int maxDigits = MAX_BITS / BITS_PER_DIGIT;
        if (!digits.matches("[0-9A-Fa-f]{1," + maxDigits + "}")) {
            throw new IllegalArgumentException("The mask to select the tag by must have 1 to " + maxDigits
                    + " hexadecimal digits.");
        }
        // Bytes need an even number of digits. The reader compares only the bits of the mask itself.
        byte[] bytes = HexFormat.of().parseHex(digits.length() % 2 == 0 ? digits : digits + "0");
        return new TagSelection(bank, startBit, digits.length() * BITS_PER_DIGIT, bytes);
    }
}
