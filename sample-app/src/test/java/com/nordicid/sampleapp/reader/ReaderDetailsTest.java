package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.AccBattery;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReaderDetailsTest {
    @ParameterizedTest
    @CsvSource({
        "78, false, 78%",
        "78, true,  '78%, charging'",
        "-1, true,  Charging",
        "-1, false, Not available",
    })
    void describesTheBattery(int percentage, boolean charging, String text) {
        AccBattery battery = new AccBattery();
        battery.percentage = percentage;
        battery.charging = charging;
        assertEquals(text, ReaderDetails.describe(battery));
    }
}
