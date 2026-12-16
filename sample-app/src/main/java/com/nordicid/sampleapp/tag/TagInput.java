package com.nordicid.sampleapp.tag;

import java.util.HexFormat;

/** Reads values that a user types. The messages of the exceptions are for the user. */
public final class TagInput {
    /** The length field of the PC has 5 bits, and counts words of 2 bytes. */
    private static final int MAX_EPC_WORDS = 31;
    private static final int DIGITS_PER_WORD = 4;

    private TagInput() {
    }

    /**
     * Reads a password of 32 bits.
     *
     * @param text a decimal number, or a hexadecimal one that starts with 0x. An empty text is 0, for no password.
     * @throws IllegalArgumentException if it is not a valid password
     */
    public static int parsePassword(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        try {
            return trimmed.matches("0[xX].+")
                    ? Integer.parseUnsignedInt(trimmed.substring(2), 16) : Integer.parseUnsignedInt(trimmed);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("The password must be a number such as 1234 or 0x12AB34CD.");
        }
    }

    /** @throws IllegalArgumentException if the text is not a valid EPC */
    public static byte[] parseEpc(String text) {
        String digits = text.replaceAll("\\s", "");
        int words = digits.length() / DIGITS_PER_WORD;
        if (!digits.matches("[0-9A-Fa-f]+") || digits.length() % DIGITS_PER_WORD != 0 || words > MAX_EPC_WORDS) {
            throw new IllegalArgumentException("An EPC must have 4, 8, 12 and so on up to "
                    + MAX_EPC_WORDS * DIGITS_PER_WORD + " hexadecimal digits. This one has " + digits.length()
                    + " characters.");
        }
        return HexFormat.of().parseHex(digits);
    }
}
