package com.nordicid.sampleapp.accessory;

import com.nordicid.nurapi.AccBarcodeResult;
import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.nurapi.NurApiException;
import com.nordicid.sampleapp.accessory.BarcodeResult.Outcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BarcodeResultTest {
    @Test
    void hasTextOfBarcode() throws Exception {
        assertEquals(new BarcodeResult(Outcome.READ, "LOC-A-04-12"),
                BarcodeResult.of(result(NurApiErrors.NUR_SUCCESS, "LOC-A-04-12"), false));
    }

    @Test
    void keepsBarcodeThatWasReadWhileCancelling() throws Exception {
        assertEquals(new BarcodeResult(Outcome.READ, "123"),
                BarcodeResult.of(result(NurApiErrors.NUR_SUCCESS, "123"), true));
    }

    @Test
    void tellsWhyThereIsNoBarcode() throws Exception {
        assertEquals(new BarcodeResult(Outcome.NOT_FOUND, null),
                BarcodeResult.of(result(NurApiErrors.NO_TAG, ""), false));
        assertEquals(BarcodeResult.CANCELLED, BarcodeResult.of(result(NurApiErrors.NO_TAG, ""), true));
        assertEquals(BarcodeResult.CANCELLED, BarcodeResult.of(result(NurApiErrors.NOT_READY, ""), false));
    }

    @Test
    void failsWithOtherErrors() {
        assertThrows(NurApiException.class, () -> BarcodeResult.of(result(NurApiErrors.HW_MISMATCH, ""), false));
    }

    private static AccBarcodeResult result(int status, String text) {
        AccBarcodeResult result = new AccBarcodeResult();
        result.status = status;
        result.strBarcode = text;
        return result;
    }
}
