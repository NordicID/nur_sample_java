package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;

/**
 * What the inventory has found out about one tag.
 *
 * @param tid       the tag identification with the type and the serial number of the chip, if the tag sent it with
 *                  FastID, or empty
 * @param data      tag memory as hexadecimal, if the reader is set to read it during the inventory, or empty
 * @param pc        the protocol control word of the tag, which has the length of the EPC
 * @param rssi      the signal strength of the last read, in dBm
 * @param signal    the signal strength of the last read, from 0 to 100
 * @param firstSeen when the tag was read first, in milliseconds as in {@link System#currentTimeMillis()}
 */
public record TagRecord(String epc, String tid, String data, int pc, int rssi, double averageRssi, int minRssi,
                        int maxRssi, int signal, int reads, String antenna, long firstSeen, long lastSeen) {

    static TagRecord first(TagIdentity identity, NurTag tag, long now) {
        int rssi = tag.getRssi();
        return new TagRecord(identity.epc(), identity.tid(), dataOf(tag), identity.pc(), rssi, rssi, rssi, rssi,
                tag.getScaledRssi(), tag.getUpdateCount(), tag.getPhysicalAntenna(), now, now);
    }

    TagRecord seenAgain(NurTag tag, long now) {
        // NurApi counts the reads since the last result, but keeps only the signal strength of the last one.
        int readsSince = tag.getUpdateCount();
        int newReads = reads + readsSince;
        int newRssi = tag.getRssi();
        return new TagRecord(epc, tid, dataOf(tag), pc, newRssi,
                averageRssi + (newRssi - averageRssi) * readsSince / newReads,
                Math.min(minRssi, newRssi), Math.max(maxRssi, newRssi),
                tag.getScaledRssi(), newReads, tag.getPhysicalAntenna(), firstSeen, now);
    }

    private static String dataOf(NurTag tag) {
        return tag.getIrData() == null ? "" : NurApi.byteArrayToHexString(tag.getIrData());
    }
}
