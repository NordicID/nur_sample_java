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
 * <p>Many tags can be in range, and they can even have the same EPC. So the tag is identified once, and all later
 * commands select that tag. If the TID has a serial number, they select the tag by it, which is safe also while the EPC
 * changes: the reader writes in several steps, and selects the tag again for each one.
 *
 * <p>All methods wait for the reader, so do not call them on the thread of the user interface.
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-and-writing-tags">
 * Reading and writing tags</a>
 */
public final class TagAccess {
    /** A tag can move, or something can block the signal for a moment, so one failure means nothing. */
    private static final int ATTEMPTS = 5;
    /** The reader writes at most 244 bytes with one command. */
    private static final int MAX_WRITE_WORDS = 122;
    /** The reader compares at most 255 bits. */
    private static final int MAX_MASK_BYTES = 31;

    /** The EPC bank has the CRC in word 0, the PC in word 1 and the EPC after them. */
    private static final int PC_WORD = 1;
    private static final int PC_BYTES = 2;
    private static final int PC_START_BITS = 16;

    private final NurApi api;
    private final TagId tag;
    private final int password;

    /** Selects a tag by a part of its memory. The address is in bits. */
    private record Selection(MemoryBank bank, int address, byte[] mask) {
        static Selection byEpc(byte[] epc) {
            return new Selection(MemoryBank.EPC, MemoryBank.EPC_START_BITS, cut(epc));
        }

        /** With the length in the PC, a longer EPC with the same start does not match. */
        static Selection byPcAndEpc(byte[] pcAndEpc) {
            return new Selection(MemoryBank.EPC, PC_START_BITS, cut(pcAndEpc));
        }

        static Selection byTid(byte[] tid) {
            return new Selection(MemoryBank.TID, 0, Arrays.copyOf(tid, Tid.lengthWithSerialNumber(tid)));
        }

        static Selection of(TagId tag) {
            return tag.hasSerialNumber() ? byTid(tag.tid()) : byPcAndEpc(join(tag.pc(), tag.epc()));
        }

        private static byte[] cut(byte[] mask) {
            return Arrays.copyOf(mask, Math.min(mask.length, MAX_MASK_BYTES));
        }
    }

    /** @param password the access password of the tag, or 0 if its memory is not locked */
    public TagAccess(NurApi api, TagId tag, int password) {
        this.api = api;
        this.tag = tag;
        this.password = password;
    }

    /**
     * Finds the tag with an EPC, and reads what later commands need to select it. If several tags have this EPC, it
     * takes the one that answers first.
     *
     * @param tid the TID of the tag, if the inventory got it with FastID, or empty
     */
    public static TagId identify(NurApi api, byte[] epc, byte[] tid) throws Exception {
        if (epc.length == 0) {
            throw new TagException("This tag has an empty EPC, so it cannot be told from other tags.");
        }
        TagAccess access = new TagAccess(api, null, 0); // these memory banks can be read without a password
        boolean tidKnown = Tid.hasSerialNumber(tid, 0);
        Selection selection = tidKnown ? Selection.byTid(tid) : Selection.byEpc(epc);
        byte[] pcAndEpc = access.readPcAndEpc(selection, epc);
        if (!tidKnown) {
            selection = Selection.byPcAndEpc(pcAndEpc);
        }
        TagId found = new TagId(Arrays.copyOf(pcAndEpc, PC_BYTES), epc, access.readAll(selection, MemoryBank.TID));
        if (found.hasSerialNumber()) {
            access.readPcAndEpc(Selection.byTid(found.tid()), epc); // checks that both belong to the same tag
        }
        return found;
    }

    /**
     * Reads a whole memory bank. Of a very large one, the reader returns only the beginning.
     *
     * @return the content, which is empty if the tag does not have this bank
     */
    public byte[] read(MemoryBank bank) throws Exception {
        return readAll(Selection.of(tag), bank);
    }

    /** Measures the signal strength of the tag once, in dBm. */
    public int measureRssi() throws Exception {
        Selection selection = Selection.of(tag);
        // Without the flag to start continuous tracing, the reader measures only once.
        return api.traceTag(selection.bank().number(), selection.address(), selection.mask().length * 8,
                selection.mask(), NurApi.TRACETAG_NO_EPC).rssi;
    }

    /**
     * Writes the words of a bank that are different, and checks that the tag has them.
     *
     * @param before the content of the bank that was read earlier
     * @param after  the new content, with the same length
     * @throws TagException if writing failed. The message tells what has been written.
     */
    public void write(MemoryBank bank, byte[] before, byte[] after) throws Exception {
        if (!tag.hasSerialNumber() && PC_BYTES + tag.epc().length > MAX_MASK_BYTES) {
            throw new TagException("This tag has no serial number and a very long EPC, so it cannot be selected"
                    + " safely. Nothing was written.");
        }
        Selection selection = Selection.of(tag);
        if (!Arrays.equals(before, readAll(selection, bank))) {
            throw new TagException("The memory is not the same any more as when it was read, so nothing was written."
                    + " Read it again.");
        }

        List<WordRange> changes = WordRange.changes(before, after, MAX_WRITE_WORDS);
        for (int i = 0; i < changes.size(); i++) {
            WordRange range = changes.get(i);
            String written = i == 0 ? "" : "Written: " + describe(changes.subList(0, i)) + ". ";
            byte[] data = range.of(after);
            try {
                write(selection, bank, range.address(), data);
            } catch (Exception e) {
                throw new TagException(written + "Writing " + range + " failed, and a part of it can be on the tag. "
                        + explain(e), e);
            }
            checkWritten(selection, bank, range, data, written);
        }
    }

    private void checkWritten(Selection selection, MemoryBank bank, WordRange range, byte[] data, String written)
            throws TagException {
        byte[] content;
        try {
            content = read(selection, bank, range.address(), range.bytes());
        } catch (Exception e) {
            throw new TagException(written + "Checking " + range + " after writing failed. " + explain(e), e);
        }
        if (!Arrays.equals(data, content)) {
            throw new TagException(written + "The tag has other data in " + range + " than was written.", null);
        }
    }

    private static String describe(List<WordRange> ranges) {
        return ranges.stream().map(WordRange::toString).collect(Collectors.joining(", "));
    }

    /**
     * Writes a new EPC with any length, and checks that the tag has it. If this fails, it can be called again, also
     * when the tag has a part of the new EPC.
     *
     * @return the tag with its new EPC
     * @throws TagException if writing failed, or if the tag has no serial number to select it by
     */
    public TagId writeEpc(byte[] newEpc) throws Exception {
        if (!tag.hasSerialNumber()) {
            throw new TagException("This tag has no serial number, so it cannot be selected while its EPC changes."
                    + " Nothing was written.");
        }
        Selection selection = Selection.of(tag);
        byte[] oldPc = read(selection, MemoryBank.EPC, PC_WORD, PC_BYTES);
        try {
            write(selection, MemoryBank.EPC, PC_WORD, withPc(oldPc, newEpc));
            byte[] pcAndEpc = read(selection, MemoryBank.EPC, PC_WORD, PC_BYTES + newEpc.length);
            if (!hasEpc(pcAndEpc, newEpc)) {
                throw new TagException("The tag does not have the whole EPC.");
            }
            return new TagId(Arrays.copyOf(pcAndEpc, PC_BYTES), newEpc, tag.tid());
        } catch (Exception e) {
            throw new TagException("Writing the EPC failed, and the tag can have a part of it. " + explain(e)
                    + " Then write the EPC again, or a shorter one.", e);
        }
    }

    /** Reads the PC and the EPC, and checks that the tag has this EPC. */
    private byte[] readPcAndEpc(Selection selection, byte[] epc) throws Exception {
        byte[] pcAndEpc = read(selection, MemoryBank.EPC, PC_WORD, PC_BYTES + epc.length);
        if (!hasEpc(pcAndEpc, epc)) {
            throw new TagException("Another tag answered. Keep other tags away and try again.");
        }
        return pcAndEpc;
    }

    /** Checks the length in the PC too. Without that, a longer EPC with the same start would also match. */
    static boolean hasEpc(byte[] pcAndEpc, byte[] epc) {
        int lengthInWords = (pcAndEpc[0] & 0xFF) >> 3;
        return lengthInWords * WordRange.WORD_BYTES == epc.length
                && Arrays.equals(Arrays.copyOfRange(pcAndEpc, PC_BYTES, pcAndEpc.length), epc);
    }

    /** Puts the PC before the EPC. Its first 5 bits are the length of the EPC in words, and the others stay. */
    static byte[] withPc(byte[] oldPc, byte[] newEpc) {
        byte[] pc = {(byte) (newEpc.length / WordRange.WORD_BYTES << 3 | oldPc[0] & 0x07), oldPc[1]};
        return join(pc, newEpc);
    }

    private static byte[] join(byte[] first, byte[] second) {
        byte[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private byte[] readAll(Selection selection, MemoryBank bank) throws Exception {
        byte[] content = readWithAttempts(selection, bank, 0, 0); // a length of 0 means all
        return content == null ? new byte[0] : content;
    }

    private byte[] read(Selection selection, MemoryBank bank, int address, int bytes) throws Exception {
        byte[] content = readWithAttempts(selection, bank, address, bytes);
        if (content == null || content.length != bytes) {
            throw new TagException("The tag did not send all data. Try again.");
        }
        return content;
    }

    private byte[] readWithAttempts(Selection selection, MemoryBank bank, int address, int bytes) throws Exception {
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

    /** Whether a command failed because the reader does not answer. Then the next one would only wait again. */
    public static boolean isReaderGone(Throwable failure) {
        Throwable reason = failure instanceof TagException && failure.getCause() != null ? failure.getCause() : failure;
        return reason instanceof TimeoutException || reason instanceof IllegalStateException
                || reason instanceof NurApiException e && e.error == NurApiErrors.TR_NOT_CONNECTED;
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
                case NurApiErrors.TR_NOT_CONNECTED:
                    return "The connection to the reader was lost.";
                case NurApiErrors.G2_TAG_INSUF_POWER:
                    return "The tag got too little power. Move it closer to the antenna.";
                default:
                    break;
            }
        }
        return String.valueOf(failure.getMessage());
    }
}
