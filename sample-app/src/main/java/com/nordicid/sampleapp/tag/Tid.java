package com.nordicid.sampleapp.tag;

/**
 * Knowledge about the TID, the memory bank that identifies the chip of a tag.
 *
 * <p>A TID starts with the type of the chip in 4 bytes. If it goes on, the next 2 bytes tell what follows. This can be
 * a serial number, and then no two tags have the same TID.
 */
public final class Tid {
    /** The length of a TID with the shortest serial number. FastID sends this much. */
    public static final int FAST_ID_BYTES = 12;

    /** The first byte of every TID of a Gen2 tag. */
    private static final int GEN2_CLASS = 0xE2;
    /** The bit in the second byte that tells that the TID goes on after the type. */
    private static final int IS_EXTENDED = 0x80;
    /** The byte with the length of the serial number in its highest 3 bits. 0 means that there is none. */
    private static final int LENGTH_INDEX = 4;

    private Tid() {
    }

    /** Checks if a TID with a serial number starts at an index. */
    public static boolean hasSerialNumber(byte[] bytes, int index) {
        return bytes.length - index >= FAST_ID_BYTES && (bytes[index] & 0xFF) == GEN2_CLASS
                && (bytes[index + 1] & IS_EXTENDED) != 0 && serialNumberCode(bytes, index) != 0;
    }

    private static int serialNumberCode(byte[] bytes, int index) {
        return (bytes[index + LENGTH_INDEX] & 0xFF) >> 5;
    }

    /**
     * Returns how long a TID is up to the end of its serial number.
     *
     * @return the length in bytes, or 0 if it has no serial number
     */
    static int lengthWithSerialNumber(byte[] bytes) {
        if (!hasSerialNumber(bytes, 0)) {
            return 0;
        }
        int length = FAST_ID_BYTES + 2 * (serialNumberCode(bytes, 0) - 1); // each step is one word more
        return Math.min(length, bytes.length);
    }
}
