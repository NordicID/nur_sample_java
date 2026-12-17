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
 * <p>Many tags can be in range, and they can even have the same EPC. So the tag is identified once. Each later command
 * selects it as the {@link TagSelector} says, and checks that it is the identified tag before it reads or writes.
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

    /** The EPC bank has the CRC in word 0, the PC in word 1 and the EPC after them. */
    private static final int PC_WORD = 1;
    private static final int PC_BYTES = 2;

    private final NurApi api;
    private final TagId tag;
    private final int password;

    /** Selects the tag in the way that the user wants. */
    private final TagSelection selection;
    /** Selects the tag in the safest way, to check what the commands have done. */
    private final TagSelection safestSelection;

    /**
     * @param password the access password of the tag, or 0 if its memory is not locked
     * @throws IllegalArgumentException if the tag cannot be selected like this. The message is for the user.
     */
    public TagAccess(NurApi api, TagId tag, TagSelector selector, int password) {
        this.api = api;
        this.tag = tag;
        this.password = password;
        selection = selector.selectionFor(tag);
        safestSelection = TagSelector.defaultFor(tag).selectionFor(tag);
    }

    /** For {@link #identify}, when the tag is not known yet. */
    private TagAccess(NurApi api) {
        this.api = api;
        tag = null;
        password = 0; // the memory that is read then needs no password
        selection = null;
        safestSelection = null;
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
        TagAccess access = new TagAccess(api);
        boolean tidKnown = Tid.hasSerialNumber(tid, 0);
        TagSelection first = tidKnown ? TagSelection.byTid(tid) : TagSelection.byEpc(epc);
        byte[] pcAndEpc = access.readPcAndEpc(first, epc);
        if (!tidKnown) {
            first = TagSelection.byPcAndEpc(pcAndEpc);
        }
        TagId found = new TagId(Arrays.copyOf(pcAndEpc, PC_BYTES), epc, access.readAll(first, MemoryBank.TID));
        if (found.hasSerialNumber()) {
            access.readPcAndEpc(TagSelection.byTid(found.tid()), epc); // checks that both belong to the same tag
        }
        return found;
    }

    /**
     * Reads a whole memory bank. Of a very large one, the reader returns only the beginning.
     *
     * @return the content, which is empty if the tag does not have this bank
     */
    public byte[] read(MemoryBank bank) throws Exception {
        checkSelectedTag();
        return readAll(selection, bank);
    }

    /**
     * Checks that the selected tag is the identified one. This does not help if several tags match, because another one
     * can answer the next time. The user must then keep the others away.
     */
    private void checkSelectedTag() throws Exception {
        checkTid();
        if (!tag.hasSerialNumber()) {
            readPcAndEpc(selection, tag.epc()); // other tags can have the same TID
        }
    }

    private void checkTid() throws Exception {
        if (!Arrays.equals(tag.tid(), readAll(selection, MemoryBank.TID))) {
            throw new TagException("Another tag answered, so nothing was done. Keep other tags away, or select the tag"
                    + " in another way.");
        }
    }

    /** Measures the signal strength of the tag once, in dBm. */
    public int measureRssi() throws Exception {
        // Without the flag to start continuous tracing, the reader measures only once.
        return api.traceTag(selection.bank().number(), selection.startBit(), selection.bits(), selection.mask(),
                NurApi.TRACETAG_NO_EPC).rssi;
    }

    /**
     * Writes the words of a bank that are different, and checks that the tag has them.
     *
     * @param before the content of the bank that was read earlier
     * @param after  the new content, with the same length
     * @throws TagException if writing failed. The message tells what has been written.
     */
    public void write(MemoryBank bank, byte[] before, byte[] after) throws Exception {
        checkSelectedTag();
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
                write(bank, range.address(), data);
            } catch (Exception e) {
                throw new TagException(written + "Writing " + range + " failed, and a part of it can be on the tag. "
                        + explain(e), e);
            }
            checkWritten(bank, range, data, written);
        }
    }

    private void checkWritten(MemoryBank bank, WordRange range, byte[] data, String written)
            throws TagException {
        byte[] content;
        try {
            content = read(safestSelection, bank, range.address(), range.bytes());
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
     * Writes a new EPC with any length, and checks that the tag has it.
     *
     * <p>The reader writes in several steps, and selects the tag again for each one. If the tag is selected by its EPC,
     * the reader can lose it on the way. If it is selected in another way, this can be called again after a failure.
     *
     * @return the tag with its new EPC
     * @throws TagException if writing failed
     */
    public TagId writeEpc(byte[] newEpc) throws Exception {
        checkTid(); // not the EPC, because after a failure it can be a mixture of the old and the new one
        byte[] oldPc = read(selection, MemoryBank.EPC, PC_WORD, PC_BYTES);
        byte[] pcAndEpc = withPc(oldPc, newEpc);
        Exception failure = null;
        try {
            write(MemoryBank.EPC, PC_WORD, pcAndEpc);
        } catch (Exception e) {
            failure = e;
        }
        if (!isReaderGone(failure) && hasNewEpc(pcAndEpc, newEpc)) {
            return new TagId(Arrays.copyOf(pcAndEpc, PC_BYTES), newEpc, tag.tid());
        }
        String reason = failure == null ? "The new EPC was not found on the tag." : explain(failure);
        throw new TagException("Writing the EPC failed, and the tag can have a part of it. " + reason
                + " Then write the EPC again. If the tag is not found any more, select it by the TID, or close this"
                + " window and run the inventory again.", failure);
    }

    private boolean hasNewEpc(byte[] pcAndEpc, byte[] newEpc) {
        TagSelection newSelection =
                tag.hasSerialNumber() ? safestSelection : TagSelection.byPcAndEpc(pcAndEpc);
        try {
            return hasEpc(read(newSelection, MemoryBank.EPC, PC_WORD, pcAndEpc.length), newEpc);
        } catch (Exception e) {
            return false; // the caller reports that the EPC was not found
        }
    }

    /** Reads the PC and the EPC, and checks that the tag has this EPC. */
    private byte[] readPcAndEpc(TagSelection by, byte[] epc) throws Exception {
        byte[] pcAndEpc = read(by, MemoryBank.EPC, PC_WORD, PC_BYTES + epc.length);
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
        return Bytes.join(pc, newEpc);
    }

    private byte[] readAll(TagSelection by, MemoryBank bank) throws Exception {
        byte[] content = readWithAttempts(by, bank, 0, 0); // a length of 0 means all
        return content == null ? new byte[0] : content;
    }

    private byte[] read(TagSelection by, MemoryBank bank, int address, int bytes) throws Exception {
        byte[] content = readWithAttempts(by, bank, address, bytes);
        if (content == null || content.length != bytes) {
            throw new TagException("The tag did not send all data. Try again.");
        }
        return content;
    }

    private byte[] readWithAttempts(TagSelection by, MemoryBank bank, int address, int bytes) throws Exception {
        int selectionBank = by.bank().number();
        // With a password of 0 the reader would still send it to the tag, which can refuse that.
        return repeat(() -> password == 0
                ? api.readTag(selectionBank, by.startBit(), by.bits(), by.mask(), bank.number(), address, bytes)
                : api.readTag(password, selectionBank, by.startBit(), by.bits(), by.mask(), bank.number(), address,
                        bytes));
    }

    private void write(MemoryBank bank, int address, byte[] data) throws Exception {
        int selectionBank = selection.bank().number();
        repeat(() -> {
            if (password == 0) {
                api.writeTag(selectionBank, selection.startBit(), selection.bits(), selection.mask(), bank.number(),
                        address, data.length, data);
            } else {
                api.writeTag(password, selectionBank, selection.startBit(), selection.bits(), selection.mask(),
                        bank.number(), address, data.length, data);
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
                    return "The tag did not answer. Move it closer, or check what it is selected by.";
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
