package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.sampleapp.inventory.ReaderSettings.RssiRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReaderSettingsTest {
    private static final RssiRange NO_LIMIT = new RssiRange(0, 0);

    @Test
    void writesNothingWithoutChanges() {
        assertEquals(0, settings(3, NO_LIMIT, 0).changesFrom(settings(3, NO_LIMIT, 0)));
    }

    @Test
    void writesOnlyTheChanges() {
        assertEquals(NurApi.SETUP_TXLEVEL | NurApi.SETUP_READRSSIFILTER,
                settings(3, new RssiRange(-60, 0), 0).changesFrom(settings(0, NO_LIMIT, 0)));
        assertEquals(NurApi.SETUP_TO_SLEEP_TIME, settings(0, NO_LIMIT, 500).changesFrom(settings(0, NO_LIMIT, 0)));
    }

    private static ReaderSettings settings(int txLevel, RssiRange readRssi, int sleepAfterMs) {
        return new ReaderSettings(txLevel, NurApi.RFPROFILE_NOMINAL, 1, NurApi.ANTENNAID_AUTOSELECT, NO_LIMIT,
                readRssi, NO_LIMIT, 200, 500, NurApi.AUTOPER_OFF, sleepAfterMs);
    }
}
