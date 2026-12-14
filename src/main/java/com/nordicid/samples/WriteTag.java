package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;
import com.nordicid.samples.common.TagSelection;

import java.util.Arrays;

/**
 * Writes the EPC of one tag.
 *
 * <p>Without a new EPC it writes the one that the tag already has. This shows that the tag can be written,
 * but does not change it.
 *
 * <p>What you need: a reader and one tag near it that you may change. With several tags, give the EPC of
 * one as an argument. Keep tags with the same EPC away, because the reader cannot tell them apart. Writing
 * needs more power than reading, so keep the tag close to the reader.
 *
 * <p>Run it without a change, for a tag with a given EPC, and with a new EPC for that tag:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=WriteTag
 * ./gradlew run --console=plain -q -Psample=WriteTag --args="112233445566778899AABBCC"
 * ./gradlew run --console=plain -q -Psample=WriteTag --args="112233445566778899AABBCC 112233445566778899AABBDD"
 * </pre>
 * For a reader that is not on USB, add it as an argument, such as {@code tcp://192.168.1.110}.
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#write-a-new-epc">
 * Write a new EPC</a>
 */
public class WriteTag {
    /** Long enough for the serial number of the chip. A tag with a shorter TID gives an error. */
    private static final int TID_BYTES = 12;

    /** The EPC bank has the CRC in word 0, the PC in word 1 and the EPC after them. */
    private static final int PC_WORD = 1;
    private static final int PC_BYTES = 2;

    public static void main(String[] args) throws Exception {
        byte[] wantedEpc;
        byte[] newEpc;
        try {
            wantedEpc = TagSelection.epcArgument(args, 0);
            newEpc = TagSelection.epcArgument(args, 1);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
            return;
        }

        NurApi api = ReaderConnection.open(args, new ReaderEvents(), 2);
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            byte[] epc = TagSelection.select(api, wantedEpc);
            if (epc != null) {
                writeEpc(api, epc, newEpc == null ? epc : newEpc);
            }
        } catch (Exception e) {
            System.out.println("Cannot read the tag: " + e);
        } finally {
            api.dispose();
        }
    }

    private static void writeEpc(NurApi api, byte[] epc, byte[] newEpc) throws Exception {
        // Select the tag by its TID, which stays the same. The reader writes in several steps and selects the
        // tag again for each one. With the EPC, it would not find the tag after the first step has changed it.
        // This is why the sample does not use NurApi.writeEpcByEpc().
        byte[] tid = api.readTagByEpc(epc, epc.length, NurApi.BANK_TID, 0, TID_BYTES);

        // Another tag can have answered, if its EPC starts with the same digits. Do not write to that one.
        byte[] before = readPcAndEpc(api, tid, epc.length);
        if (!hasEpc(before, epc)) {
            System.out.println("Another tag answered. Keep other tags away and try again.");
            return;
        }

        // The first 5 bits of the PC are the length of the EPC in words. Keep its other bits.
        byte[] pcAndEpc = new byte[PC_BYTES + newEpc.length];
        pcAndEpc[0] = (byte) (newEpc.length / 2 << 3 | before[0] & 0x07);
        pcAndEpc[1] = before[1];
        System.arraycopy(newEpc, 0, pcAndEpc, PC_BYTES, newEpc.length);

        System.out.println("Writing the EPC " + NurApi.byteArrayToHexString(newEpc));
        try {
            api.writeTag(NurApi.BANK_TID, 0, tid.length * 8, tid,
                    NurApi.BANK_EPC, PC_WORD, pcAndEpc.length, pcAndEpc);
        } catch (Exception e) {
            System.out.println("Writing failed: " + e);
            System.out.println("The tag may have only a part of the new EPC now. SimpleInventory shows its EPC,"
                    + " and you can write it again.");
            return;
        }

        boolean written = hasEpc(readPcAndEpc(api, tid, newEpc.length), newEpc);
        System.out.println(written ? "The tag has the EPC." : "The tag does not have the whole EPC.");
    }

    private static byte[] readPcAndEpc(NurApi api, byte[] tid, int epcLength) throws Exception {
        return api.readTag(NurApi.BANK_TID, 0, tid.length * 8, tid,
                NurApi.BANK_EPC, PC_WORD, PC_BYTES + epcLength);
    }

    /** Checks the length in the PC too. Without that, a longer EPC with the same start would also match. */
    private static boolean hasEpc(byte[] pcAndEpc, byte[] epc) {
        int lengthInWords = (pcAndEpc[0] & 0xFF) >> 3;
        return lengthInWords * 2 == epc.length
                && Arrays.equals(Arrays.copyOfRange(pcAndEpc, PC_BYTES, pcAndEpc.length), epc);
    }
}
