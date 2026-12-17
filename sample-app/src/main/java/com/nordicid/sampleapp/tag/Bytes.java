package com.nordicid.sampleapp.tag;

import java.util.Arrays;

/** A helper for arrays. */
final class Bytes {
    private Bytes() {
    }

    static byte[] join(byte[] first, byte[] second) {
        byte[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }
}
