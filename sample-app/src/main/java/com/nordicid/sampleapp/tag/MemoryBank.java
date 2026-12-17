package com.nordicid.sampleapp.tag;

import com.nordicid.nurapi.NurApi;

/** The memory banks of a tag. */
public enum MemoryBank {
    RESERVED("Reserved", NurApi.BANK_PASSWD),
    EPC("EPC", NurApi.BANK_EPC),
    TID("TID", NurApi.BANK_TID),
    USER("User", NurApi.BANK_USER);

    /** Where the EPC starts in its bank, in bits. The CRC and the PC are before it. */
    public static final int EPC_START_BITS = 32;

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

    /** Where a mask usually starts. The EPC bank has a checksum and the PC before the EPC. */
    public int defaultStartBit() {
        return this == EPC ? EPC_START_BITS : 0;
    }

    /** The name for the user. */
    @Override
    public String toString() {
        return label;
    }
}
