package com.nordicid.sampleapp.tag;

/** A failure with a message for the user. */
public final class TagException extends Exception {
    private static final long serialVersionUID = 1;

    private final boolean tagChanged;

    TagException(String message) {
        super(message);
        tagChanged = false;
    }

    /**
     * A failure after which the tag can have a part of the new data.
     *
     * @param cause the failure of the command, or null if the command itself succeeded
     */
    TagException(String message, Throwable cause) {
        super(message, cause);
        tagChanged = true;
    }

    /** Whether the tag can have other data now than before. */
    public boolean canHaveChangedTag() {
        return tagChanged;
    }
}
