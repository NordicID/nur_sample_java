package com.nordicid.sampleapp.tag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A part of a memory bank. Tags read and write whole words of 2 bytes.
 *
 * @param address the first word
 */
record WordRange(int address, int words) {
    static final int WORD_BYTES = 2;

    /** Finds the words that are different, as ranges of at most {@code maxWords}. Both arrays have the same length. */
    static List<WordRange> changes(byte[] before, byte[] after, int maxWords) {
        List<WordRange> ranges = new ArrayList<>();
        int start = -1;
        int wordCount = after.length / WORD_BYTES;
        for (int word = 0; word < wordCount; word++) {
            int index = word * WORD_BYTES;
            boolean changed = before[index] != after[index] || before[index + 1] != after[index + 1];
            if (start >= 0 && (!changed || word - start == maxWords)) {
                ranges.add(new WordRange(start, word - start));
                start = -1;
            }
            if (changed && start < 0) {
                start = word;
            }
        }
        if (start >= 0) {
            ranges.add(new WordRange(start, wordCount - start));
        }
        return ranges;
    }

    int bytes() {
        return words * WORD_BYTES;
    }

    /** Takes this part out of the content of the whole bank. */
    byte[] of(byte[] bank) {
        return Arrays.copyOfRange(bank, address * WORD_BYTES, (address + words) * WORD_BYTES);
    }

    @Override
    public String toString() {
        return words == 1 ? "word " + address : "words " + address + " to " + (address + words - 1);
    }
}
