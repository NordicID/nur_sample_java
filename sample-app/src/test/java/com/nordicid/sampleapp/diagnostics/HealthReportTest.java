package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDiagGetReport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class HealthReportTest {
    private final NurRespDiagGetReport report = new NurRespDiagGetReport();

    @Test
    void describesTimeWithTwoUnits() {
        assertEquals("59 s", HealthReport.describeTime(59_999));
        assertEquals("1 min 0 s", HealthReport.describeTime(60_000));
        assertEquals("2 h 14 min", HealthReport.describeTime((2 * 60 + 14) * 60_000));
        assertEquals("1 d 1 h", HealthReport.describeTime(25 * 3_600_000));
    }

    @Test
    void showsLargeNumbersOfReaderWithoutSign() {
        report.invTags = -1;
        assertEquals("4294967295", HealthReport.describe(report).get("Tags found"));
        assertEquals("49 d 17 h", HealthReport.describeTime(-1));
    }

    @Test
    void leavesOutTemperatureThatReaderCannotMeasure() {
        report.temperature = 1000;
        assertFalse(HealthReport.describe(report).containsKey("Temperature"));
    }

    @Test
    void showsWarnings() {
        report.temperature = 71;
        report.flags = NurApi.DIAG_REPORT_TEMP_HIGH | NurApi.DIAG_REPORT_LOWVOLT;
        assertEquals("71 °C, high", HealthReport.describe(report).get("Temperature"));
        assertEquals("Too low", HealthReport.describe(report).get("Supply voltage"));
    }
}
