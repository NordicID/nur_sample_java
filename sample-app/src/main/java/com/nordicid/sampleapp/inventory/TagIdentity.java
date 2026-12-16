package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;
import com.nordicid.sampleapp.tag.Tid;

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
    static TagIdentity of(NurTag tag, boolean fastId) {
        byte[] bytes = tag.getEpc();
        int epcLength = bytes.length - Tid.SERIALIZED_BYTES;
        if (!fastId || epcLength == 0 || !Tid.isSerializedAt(bytes, epcLength)) {
            return new TagIdentity(tag.getEpcString(), "", tag.getPC());
        }
        // Some tags count the TID in the length in the PC and others do not, so the PC does not tell if there is one.
        // The length is in the highest 5 bits, in words.
        int pc = epcLength / 2 << 11 | tag.getPC() & 0x07FF;
        return new TagIdentity(NurApi.byteArrayToHexString(bytes, 0, epcLength),
                NurApi.byteArrayToHexString(bytes, epcLength, Tid.SERIALIZED_BYTES), pc);
    }
}
