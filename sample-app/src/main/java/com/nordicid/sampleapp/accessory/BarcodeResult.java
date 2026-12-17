package com.nordicid.sampleapp.accessory;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.nurapi.NurApiException;

/**
 * How an attempt to read a barcode ended.
 *
 * @param text the barcode, or null if none was read
 */
public record BarcodeResult(Outcome outcome, String text) {
    public enum Outcome { READ, NOT_FOUND, CANCELLED }

    static final BarcodeResult CANCELLED = new BarcodeResult(Outcome.CANCELLED, null);

    /** @throws NurApiException if the barcode reader has reported an error */
    static BarcodeResult of(AccBarcodeResult result, boolean cancelled) throws NurApiException {
        if (result.status == NurApiErrors.NUR_SUCCESS) {
            return new BarcodeResult(Outcome.READ, result.strBarcode);
        }
        // Not all readers tell cancelling from a barcode that was not found.
        if (cancelled || result.status == NurApiErrors.NOT_READY) {
            return CANCELLED;
        }
        if (result.status == NurApiErrors.NO_TAG) {
            return new BarcodeResult(Outcome.NOT_FOUND, null);
        }
        throw new NurApiException(result.status);
    }
}
