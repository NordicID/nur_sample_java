package com.nordicid.sampleapp.tag;

/** A failure with a message for the user. */
final class TagException extends Exception {
    private static final long serialVersionUID = 1;

    TagException(String message) {
        super(message);
    }

    TagException(String message, Throwable cause) {
        super(message, cause);
    }
}
