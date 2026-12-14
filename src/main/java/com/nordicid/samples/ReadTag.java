package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;
import com.nordicid.samples.common.TagSelection;

/**
 * Reads the memory of one tag, and shows two ways to select the tag: by its EPC and by its TID.
 *
 * <p>The EPC is the number that an inventory shows. It can be changed, and several tags can have the same
 * one. The TID comes from the manufacturer of the chip. It cannot be changed, and with a serial number it is
 * different in every tag.
 *
 * <p>What you need: a reader and one tag near it. With several tags, give the EPC of one as an argument.
 *
 * <p>Run it, here for the only tag in range and for a tag with a given EPC:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=ReadTag
 * ./gradlew run --console=plain -q -Psample=ReadTag --args="112233445566778899AABBCC"
 * ./gradlew run --console=plain -q -Psample=ReadTag --args="tcp://192.168.1.110 112233445566778899AABBCC"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-and-writing-tags">
 * Reading and writing tags</a>
 */
public class ReadTag {
    /** Enough for the serial number in the TID of most tags. */
    private static final int TID_BYTES = 12;

    /** The EPC bank starts with the words CRC and PC. The EPC comes after them. */
    private static final int EPC_START_WORD = 2;

    public static void main(String[] args) throws Exception {
        byte[] wantedEpc;
        try {
            wantedEpc = TagSelection.epcArgument(args, 0);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
            return;
        }

        NurApi api = ReaderConnection.open(args, new ReaderEvents(), 1);
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            byte[] epc = TagSelection.select(api, wantedEpc);
            if (epc != null) {
                readTag(api, epc);
            }
        } catch (Exception e) {
            // A G2 error is normal with radio: the tag has moved, or the signal is weak. An application should
            // then try a few times.
            System.out.println("Reading failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private static void readTag(NurApi api, byte[] epc) throws Exception {
        // Addresses are in words of 16 bits, but lengths are in bytes.
        byte[] tid = api.readTagByEpc(epc, epc.length, NurApi.BANK_TID, 0, TID_BYTES);
        System.out.println("TID of the tag with this EPC: " + NurApi.byteArrayToHexString(tid));

        // Any part of the memory can select a tag. The address and length of this mask are in bits.
        byte[] found = api.readTag(NurApi.BANK_TID, 0, tid.length * 8, tid,
                NurApi.BANK_EPC, EPC_START_WORD, epc.length);
        System.out.println("EPC of the tag with this TID: " + NurApi.byteArrayToHexString(found));
    }
}
