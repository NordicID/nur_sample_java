package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;

import java.util.Arrays;

/**
 * The EPC and the TID of a tag, separated from each other.
 *
 * <p>With the Gen2X setting FastID, a tag that supports it sends its TID after the EPC, and NurApi returns both as the
 * EPC. Other tags still send only the EPC.
 *
 * @param tid the TID as hexadecimal, or empty if the tag did not send it
 * @param pc  the protocol control word, with the length of only the EPC
 */
record TagIdentity(String epc, String tid, int pc) {
    private static final int TID_BYTES = 12;
    /** The first byte of every TID of a Gen2 tag. */
    private static final int TID_CLASS = 0xE2;
    /** The bit in the second byte that tells that the TID has a serial number. FastID needs one. */
    private static final int TID_HAS_SERIAL = 0x80;

    static TagIdentity of(NurTag tag, boolean fastId) {
        byte[] bytes = tag.getEpc();
        int epcLength = bytes.length - TID_BYTES;
        if (!fastId || !hasTidAt(bytes, epcLength)) {
            return new TagIdentity(tag.getEpcString(), "", tag.getPC());
        }
        // Some tags count the TID in the length in the PC and others do not, so the PC does not tell if there is one.
        // The length is in the highest 5 bits, in words.
        int pc = epcLength / 2 << 11 | tag.getPC() & 0x07FF;
        return new TagIdentity(hexadecimal(bytes, 0, epcLength), hexadecimal(bytes, epcLength, bytes.length), pc);
    }

    private static boolean hasTidAt(byte[] bytes, int start) {
        return start > 0 && (bytes[start] & 0xFF) == TID_CLASS && (bytes[start + 1] & TID_HAS_SERIAL) != 0;
    }

    private static String hexadecimal(byte[] bytes, int from, int to) {
        return NurApi.byteArrayToHexString(Arrays.copyOfRange(bytes, from, to));
    }
}
