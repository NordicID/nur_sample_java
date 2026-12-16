package com.nordicid.sampleapp.tag;

/**
 * How the user wants to select the tag for a command.
 *
 * @param bank     the memory bank to compare, only for {@link Kind#CUSTOM}
 * @param startBit where the mask starts in the bank, only for {@link Kind#CUSTOM}
 * @param mask     the hexadecimal digits to compare with, only for {@link Kind#CUSTOM}
 */
public record TagSelector(Kind kind, MemoryBank bank, int startBit, String mask) {
    public enum Kind {
        TID("TID"),
        EPC("EPC"),
        CUSTOM("Custom mask");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Selects by the TID if it has a serial number, because this is the only part that is unique and never changes. */
    public static TagSelector defaultFor(TagId tag) {
        return new TagSelector(tag.hasSerialNumber() ? Kind.TID : Kind.EPC, null, 0, null);
    }

    /** Whether writing a new EPC can change what the tag is selected by. */
    public boolean dependsOnEpc() {
        return kind == Kind.EPC || kind == Kind.CUSTOM && bank == MemoryBank.EPC;
    }

    /** @throws IllegalArgumentException if a value is not valid. The message is for the user. */
    TagSelection selectionFor(TagId tag) {
        return switch (kind) {
            case TID -> {
                if (!tag.hasSerialNumber()) {
                    throw new IllegalArgumentException("This tag has no serial number in its TID. Select it by the EPC"
                            + " or a custom mask.");
                }
                yield TagSelection.byTid(tag.tid());
            }
            case EPC -> TagSelection.byPcAndEpc(tag.pcAndEpc());
            case CUSTOM -> TagSelection.byMask(bank, startBit, mask);
        };
    }
}
