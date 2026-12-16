package com.nordicid.sampleapp.tag;

import com.nordicid.nurapi.NurApi;

/** The memory banks of a tag. */
public enum MemoryBank {
    RESERVED("Reserved", NurApi.BANK_PASSWD),
    EPC("EPC", NurApi.BANK_EPC),
    TID("TID", NurApi.BANK_TID),
    USER("User", NurApi.BANK_USER);

    private final String label;
    private final int number;

    MemoryBank(String label, int number) {
        this.label = label;
        this.number = number;
    }

    /** @throws IllegalArgumentException if there is no bank with this number */
    public static MemoryBank of(int number) {
        for (MemoryBank bank : values()) {
            if (bank.number == number) {
                return bank;
            }
        }
        throw new IllegalArgumentException("Unknown memory bank: " + number);
    }

    /** The number of the bank in NurApi. */
    public int number() {
        return number;
    }

    /** The name for the user. */
    @Override
    public String toString() {
        return label;
    }
}
