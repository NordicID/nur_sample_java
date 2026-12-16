package com.nordicid.sampleapp.tag;

/** Knowledge about the TID, the memory bank that identifies the chip of a tag. */
public final class Tid {
    /** The length of a TID with a serial number. Some tags have more data after it. */
    public static final int SERIALIZED_BYTES = 12;

    /** The first byte of every TID of a Gen2 tag. */
    private static final int GEN2_CLASS = 0xE2;
    /** The bit in the second byte that tells that the TID has a serial number. */
    private static final int HAS_SERIAL_NUMBER = 0x80;

    private Tid() {
    }

    /** Checks if there is a TID with a serial number at an index. No two tags have the same one. */
    public static boolean isSerializedAt(byte[] bytes, int index) {
        return index >= 0 && bytes.length - index >= SERIALIZED_BYTES
                && (bytes[index] & 0xFF) == GEN2_CLASS && (bytes[index + 1] & HAS_SERIAL_NUMBER) != 0;
    }
}
