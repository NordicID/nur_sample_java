package com.nordicid.sampleapp.tag;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.nurapi.NurApiException;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Reads and writes the memory of one tag.
 *
 * <p>Many tags can be in range, so each command selects the tag by a part of its memory. Reading uses the EPC.
 * Writing uses the TID if it has a serial number, because the reader writes in several steps and selects the tag again
 * for each one. With the EPC, it would not find the tag any more after the first step has changed it.
 *
 * <p>All methods wait for the reader, so do not call them on the thread of the user interface.
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-and-writing-tags">
 * Reading and writing tags</a>
 */
public final class TagAccess {
    /** A tag can move, or something can block the signal for a moment, so one failure means nothing. */
    private static final int ATTEMPTS = 5;
    private static final int MAX_WRITE_WORDS = 122;
    /** The reader accepts a mask of at most 255 bits. */
    private static final int MAX_MASK_BYTES = 31;

    /** The EPC bank has the CRC in word 0, the PC in word 1 and the EPC after them. */
    private static final int PC_WORD = 1;
    private static final int PC_BYTES = 2;
    private static final int EPC_START_BITS = 32;

    private final NurApi api;
    private final byte[] epc;
    private final int password;

    /** Selects a tag by a part of its memory. The address is in bits. */
    private record Selection(MemoryBank bank, int address, byte[] mask) {
        static Selection byEpc(byte[] epc) {
            return new Selection(MemoryBank.EPC, EPC_START_BITS,
                    Arrays.copyOf(epc, Math.min(epc.length, MAX_MASK_BYTES)));
        }

        static Selection byTid(byte[] tid) {
            return new Selection(MemoryBank.TID, 0, Arrays.copyOf(tid, Tid.SERIALIZED_BYTES));
        }
    }

    /** @param password the access password of the tag, or 0 if its memory is not locked */
    public TagAccess(NurApi api, byte[] epc, int password) {
        this.api = api;
        this.epc = epc;
        this.password = password;
    }

    /**
     * Reads a whole memory bank. Of a very large one, the reader returns only the beginning.
     *
     * @return the content, which is empty if the tag does not have this bank
     */
    public byte[] read(MemoryBank bank) throws Exception {
        byte[] content = read(Selection.byEpc(epc), bank, 0, 0); // a length of 0 means all
        return content == null ? new byte[0] : content;
    }

    /**
     * Writes the words of a bank that are different, and checks that the tag has them.
     *
     * @param before the content of the bank that was read earlier
     * @param after  the new content, with the same length
     * @throws Exception if writing failed. The message for the user tells what has been written.
     */
    public void write(MemoryBank bank, byte[] before, byte[] after) throws Exception {
        byte[] tid = read(MemoryBank.TID);
        Selection selection = Tid.isSerializedAt(tid, 0) ? Selection.byTid(tid) : Selection.byEpc(epc);
        checkEpc(selection);

        List<WordRange> changes = WordRange.changes(before, after, MAX_WRITE_WORDS);
        for (int i = 0; i < changes.size(); i++) {
            WordRange range = changes.get(i);
            try {
                write(selection, bank, range.address(), range.of(after));
                if (!Arrays.equals(range.of(after), read(selection, bank, range.address(), range.bytes()))) {
                    throw new TagException("the tag has other data than was written.");
                }
            } catch (Exception e) {
                String written = i == 0 ? "" : "Written: " + describe(changes.subList(0, i)) + ". ";
                throw new TagException(written + "Writing " + range + " failed: " + explain(e), e);
            }
        }
    }

    private static String describe(List<WordRange> ranges) {
        return ranges.stream().map(WordRange::toString).collect(Collectors.joining(", "));
    }

    /**
     * Writes a new EPC with any length, and checks that the tag has it.
     *
     * @throws Exception if writing failed. The message for the user tells if the tag can have a part of the new EPC.
     */
    public void writeEpc(byte[] newEpc) throws Exception {
        byte[] tid = read(MemoryBank.TID);
        if (!Tid.isSerializedAt(tid, 0)) {
            throw new TagException("This tag has no serial number in its TID, so it cannot be selected safely while"
                    + " its EPC changes.");
        }
        Selection selection = Selection.byTid(tid);
        byte[] pc = checkEpc(selection);
        try {
            write(selection, MemoryBank.EPC, PC_WORD, withPc(pc, newEpc));
            if (!hasEpc(readPcAndEpc(selection, newEpc.length), newEpc)) {
                throw new TagException("the tag does not have the whole EPC.");
            }
        } catch (Exception e) {
            throw new TagException("Writing the EPC failed: " + explain(e) + " The tag can now have a part of the new"
                    + " EPC. Keep it near the reader and write the EPC again, or a shorter one.", e);
        }
    }

    /**
     * Checks that the selected tag is the right one. Another tag can answer, if its EPC starts with the same digits.
     *
     * @return the PC of the tag
     */
    private byte[] checkEpc(Selection selection) throws Exception {
        byte[] pcAndEpc = readPcAndEpc(selection, epc.length);
        if (!hasEpc(pcAndEpc, epc)) {
            throw new TagException("Another tag answered, so nothing was written. Keep other tags away and try again.");
        }
        return Arrays.copyOf(pcAndEpc, PC_BYTES);
    }

    private byte[] readPcAndEpc(Selection selection, int epcBytes) throws Exception {
        return read(selection, MemoryBank.EPC, PC_WORD, PC_BYTES + epcBytes);
    }

    /** Checks the length in the PC too. Without that, a longer EPC with the same start would also match. */
    static boolean hasEpc(byte[] pcAndEpc, byte[] epc) {
        int lengthInWords = (pcAndEpc[0] & 0xFF) >> 3;
        return lengthInWords * WordRange.WORD_BYTES == epc.length
                && Arrays.equals(Arrays.copyOfRange(pcAndEpc, PC_BYTES, pcAndEpc.length), epc);
    }

    /** Puts the PC before the EPC. Its first 5 bits are the length of the EPC in words, and the others stay. */
    static byte[] withPc(byte[] oldPc, byte[] newEpc) {
        byte[] result = new byte[PC_BYTES + newEpc.length];
        result[0] = (byte) (newEpc.length / WordRange.WORD_BYTES << 3 | oldPc[0] & 0x07);
        result[1] = oldPc[1];
        System.arraycopy(newEpc, 0, result, PC_BYTES, newEpc.length);
        return result;
    }

    private byte[] read(Selection selection, MemoryBank bank, int address, int bytes) throws Exception {
        byte[] mask = selection.mask();
        int selectionBank = selection.bank().number();
        // With a password of 0 the reader would still send it to the tag, which can refuse that.
        return repeat(() -> password == 0
                ? api.readTag(selectionBank, selection.address(), mask.length * 8, mask, bank.number(), address, bytes)
                : api.readTag(password, selectionBank, selection.address(), mask.length * 8, mask, bank.number(),
                        address, bytes));
    }

    private void write(Selection selection, MemoryBank bank, int address, byte[] data) throws Exception {
        byte[] mask = selection.mask();
        int selectionBank = selection.bank().number();
        repeat(() -> {
            if (password == 0) {
                api.writeTag(selectionBank, selection.address(), mask.length * 8, mask, bank.number(), address,
                        data.length, data);
            } else {
                api.writeTag(password, selectionBank, selection.address(), mask.length * 8, mask, bank.number(),
                        address, data.length, data);
            }
            return null;
        });
    }

    @FunctionalInterface
    private interface TagCommand<T> {
        T run() throws Exception;
    }

    private static <T> T repeat(TagCommand<T> command) throws Exception {
        for (int attempt = 1; ; attempt++) {
            try {
                return command.run();
            } catch (NurApiException e) {
                if (attempt == ATTEMPTS || !canSucceedLater(e.error)) {
                    throw e;
                }
            }
        }
    }

    private static boolean canSucceedLater(int error) {
        return switch (error) {
            case NurApiErrors.G2_TAG_MEM_OVERRUN, NurApiErrors.G2_TAG_MEM_LOCKED, NurApiErrors.INVALID_PARAMETER,
                    NurApiErrors.TR_NOT_CONNECTED -> false;
            default -> true;
        };
    }

    /** Explains in words for the user why a command failed, and what to do. */
    public static String explain(Throwable failure) {
        if (failure instanceof TimeoutException) {
            return "The reader does not answer. Check the connection.";
        }
        if (failure instanceof NurApiException e) {
            switch (e.error) {
                case NurApiErrors.NO_TAG, NurApiErrors.G2_SELECT:
                    return "The tag is not in range. Move it closer and try again.";
                case NurApiErrors.G2_ACCESS:
                    return "The tag did not give access. Check the access password.";
                case NurApiErrors.G2_TAG_MEM_OVERRUN:
                    return "The tag does not have this much memory.";
                case NurApiErrors.G2_TAG_MEM_LOCKED:
                    return "The memory is locked. Enter the access password of the tag.";
                case NurApiErrors.G2_TAG_INSUF_POWER:
                    return "The tag got too little power. Move it closer to the antenna.";
                default:
                    break;
            }
        }
        return String.valueOf(failure.getMessage());
    }
}
