package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiException;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;
import com.nordicid.samples.common.TagSelection;

import java.util.Arrays;
import java.util.List;

/**
 * Writes the EPC of one tag.
 *
 * <p>Without a new EPC it writes the one that the tag already has. This shows that the tag can be written,
 * but does not change it.
 *
 * <p>What you need: a reader and one tag near it that you may change. With several tags, give the EPC of
 * one as an argument. Writing needs more power than reading, so keep the tag close to the reader.
 *
 * <p>Run it without a change, for a tag with a given EPC, and with a new EPC for that tag:
 * <pre>
 * ./gradlew run --console=plain -Psample=WriteTag
 * ./gradlew run --console=plain -Psample=WriteTag --args="112233445566778899AABBCC"
 * ./gradlew run --console=plain -Psample=WriteTag --args="112233445566778899AABBCC 112233445566778899AABBDD"
 * </pre>
 * For a reader that is not on USB, add it as an argument, such as {@code tcp://192.168.1.110}.
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#write-a-new-epc">
 * Write a new EPC</a>
 */
public class WriteTag {
    /** Long enough to have the serial number, so that it is different in every tag. */
    private static final int TID_BYTES = 12;

    /** The EPC bank starts with the words CRC and PC. The EPC comes after them. */
    private static final int PC_WORD = 1;
    private static final int EPC_WORD = 2;

    public static void main(String[] args) throws Exception {
        List<String> arguments = ReaderConnection.withoutReader(args);
        byte[] newEpc = null;
        if (arguments.size() > 1) {
            newEpc = TagSelection.parseEpc(arguments.get(1));
            if (newEpc == null) {
                return; // parseEpc() has printed the reason
            }
        }

        NurApi api = ReaderConnection.open(args, new ReaderEvents(), 2);
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            byte[] epc = TagSelection.select(api, arguments);
            if (epc != null) {
                writeEpc(api, epc, newEpc == null ? epc : newEpc);
            }
        } catch (NurApiException e) {
            System.out.println("Writing failed: " + e.getMessage());
            System.out.println("The tag may have only a part of the new EPC now. Move it closer to the reader,"
                    + " look up its EPC with SimpleInventory and write again.");
        } finally {
            api.dispose();
        }
    }

    private static void writeEpc(NurApi api, byte[] epc, byte[] newEpc) throws Exception {
        // Select the tag by its TID, which stays the same. The reader writes in several steps and selects the
        // tag again for each one. With the EPC, it would not find the tag after the first step has changed it.
        byte[] tid = api.readTagByEpc(epc, epc.length, NurApi.BANK_TID, 0, TID_BYTES);
        int tidBits = tid.length * 8;

        System.out.println("Writing the EPC " + NurApi.byteArrayToHexString(newEpc));
        byte lengthBits = (byte) (newEpc.length / 2 << 3); // the first 5 bits of the PC: length in words
        if (newEpc.length == epc.length) {
            api.writeTag(NurApi.BANK_TID, 0, tidBits, tid, NurApi.BANK_EPC, EPC_WORD, newEpc.length, newEpc);
        } else {
            // The length is in the PC, so write that too. The other bits of the PC become 0.
            byte[] pcAndEpc = new byte[2 + newEpc.length];
            pcAndEpc[0] = lengthBits;
            System.arraycopy(newEpc, 0, pcAndEpc, 2, newEpc.length);
            api.writeTag(NurApi.BANK_TID, 0, tidBits, tid, NurApi.BANK_EPC, PC_WORD, pcAndEpc.length, pcAndEpc);
        }

        // Read it back to be sure that the tag has the whole EPC, and the right length.
        byte[] written = api.readTag(NurApi.BANK_TID, 0, tidBits, tid, NurApi.BANK_EPC, PC_WORD, 2 + newEpc.length);
        boolean sameLength = (written[0] & 0xF8) == (lengthBits & 0xF8);
        boolean sameEpc = Arrays.equals(Arrays.copyOfRange(written, 2, written.length), newEpc);
        System.out.println(sameLength && sameEpc ? "The tag has the EPC." : "The tag does not have the whole EPC.");
    }
}
