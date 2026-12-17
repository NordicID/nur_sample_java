package com.nordicid.sampleapp.tag;

/**
 * Identifies one tag, for {@link TagAccess}. {@link TagAccess#identify} creates it.
 *
 * @param pc  the PC, which is the 2 bytes before the EPC in the memory
 * @param tid the whole TID bank, which can be empty
 */
public record TagId(byte[] pc, byte[] epc, byte[] tid) {
    byte[] pcAndEpc() {
        return Bytes.join(pc, epc);
    }

    /** If not, another tag can have the same EPC and TID. */
    public boolean hasSerialNumber() {
        return Tid.hasSerialNumber(tid, 0);
    }
}
