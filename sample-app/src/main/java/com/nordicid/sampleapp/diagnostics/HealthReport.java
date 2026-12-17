package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDiagGetReport;

import java.util.LinkedHashMap;
import java.util.Map;

/** Reads the diagnostics report of the reader. Its counters start from 0 when the reader starts. */
public final class HealthReport {
    /** The temperature in the report of a reader that cannot measure it. */
    private static final int NO_TEMPERATURE = 1000;

    private HealthReport() {
    }

    /** Returns the values by their names, in words for the user. */
    public static Map<String, String> read(NurApi api) throws Exception {
        return describe(api.getDiagReport(NurApi.DIAG_GETREPORT_NONE));
    }

    static Map<String, String> describe(NurRespDiagGetReport report) {
        Map<String, String> values = new LinkedHashMap<>();
        if (report.temperature != NO_TEMPERATURE) {
            values.put("Temperature", report.temperature + " °C" + temperatureWarning(report.flags));
        }
        values.put("Supply voltage", (report.flags & NurApi.DIAG_REPORT_LOWVOLT) == 0 ? "Normal" : "Too low");
        values.put("Running for", describeTime(report.uptime));
        values.put("Radio on for", describeTime(report.rfActiveTime));
        values.put("Tags found", count(report.invTags));
        values.put("Collisions", count(report.invColl));
        values.put("Failed reads", count(report.readErrors));
        values.put("Failed writes", count(report.writeErrors));
        values.put("Antenna errors", count(report.antennaErrors));
        values.put("Hardware errors", count(report.hwErrors));
        return values;
    }

    private static String temperatureWarning(long flags) {
        if ((flags & NurApi.DIAG_REPORT_TEMP_OVER) != 0) {
            return ", too high";
        }
        return (flags & NurApi.DIAG_REPORT_TEMP_HIGH) != 0 ? ", high" : "";
    }

    private static String count(long value) {
        return String.valueOf(toUnsigned(value));
    }

    /** The reader has numbers without a sign, and NurApi gives the large ones as negative. */
    private static long toUnsigned(long value) {
        return value & 0xFFFFFFFFL;
    }

    /** After 49 days the reader starts from 0 again. */
    static String describeTime(long milliseconds) {
        long seconds = toUnsigned(milliseconds) / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        if (hours >= 24) {
            return hours / 24 + " d " + hours % 24 + " h";
        }
        if (hours > 0) {
            return hours + " h " + minutes % 60 + " min";
        }
        return minutes > 0 ? minutes + " min " + seconds % 60 + " s" : seconds + " s";
    }
}
