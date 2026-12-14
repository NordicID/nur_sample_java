package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurDiagReportListener;
import com.nordicid.nurapi.NurRespDiagConfig;
import com.nordicid.nurapi.NurRespDiagGetReport;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Shows the diagnostics report of the reader, first on request and then as an event that comes regularly.
 *
 * <p>The report has the temperature of the reader and counters of tags and errors since it was started. Use
 * it to watch the condition of readers that run all the time.
 *
 * <p><b>Let it run to its end</b>, which takes some seconds. The reader saves the configuration of the regular
 * reports at once, also over a restart. If you stop the sample before it has restored the configuration, the
 * reader keeps sending reports.
 *
 * <p>What you need: a reader with diagnostics, which older ones do not have. Tags are not needed.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=Diagnostics
 * ./gradlew run --console=plain -q -Psample=Diagnostics --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Reference: <a href="https://nordicid.github.io/nur_nurapi_java/">NurApi documentation</a>,
 * {@link NurApi#getDiagReport(int)} and {@link NurApi#setDiagConfig(int, int)}
 */
public class Diagnostics {
    private static final int INTERVAL_S = 2;
    private static final int TIMEOUT_S = 15;

    /** The temperature in the report of a reader that cannot measure it. */
    private static final int NO_TEMPERATURE = 1000;

    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            if (!api.getDeviceCaps().hasDiagnostics()) {
                System.out.println("This reader has no diagnostics.");
                return;
            }
            // DIAG_GETREPORT_RESET_STATS instead of NONE would set the counters to 0 after this report.
            System.out.println("Report on request");
            showReport(api.getDiagReport(NurApi.DIAG_GETREPORT_NONE));
            waitForReports(api);
        } catch (Exception e) {
            System.out.println("Failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private static void waitForReports(NurApi api) throws Exception {
        final CountDownLatch reports = new CountDownLatch(2);
        // Reports have a listener of their own. They do not come to the NurApiListener.
        api.setDiagnosticsListener(new NurDiagReportListener() {
            @Override
            public void diagReportEvent(NurRespDiagGetReport report) {
                // The reader also sends a report at once when a warning starts or ends.
                boolean periodic = (report.flags & NurApi.DIAG_REPORT_PERIODIC) != 0;
                System.out.println(periodic ? "Regular report" : "Report because of a warning");
                showReport(report);
                reports.countDown();
            }
        });

        NurRespDiagConfig original = api.getDiagConfig();
        try {
            // This writes the permanent memory of the reader, which wears out. An application should compare with
            // getDiagConfig() first, and not write the same configuration each time it starts.
            api.setDiagConfig(NurApi.DIAG_CFG_NOTIFY_PERIODIC | NurApi.DIAG_CFG_NOTIFY_WARN, INTERVAL_S);
            System.out.println("Waiting for two reports, one every " + INTERVAL_S + " seconds");
            long end = System.currentTimeMillis() + TIMEOUT_S * 1000;
            while (!reports.await(500, TimeUnit.MILLISECONDS)) {
                if (System.currentTimeMillis() > end) {
                    System.out.println("The reader did not send them in " + TIMEOUT_S + " seconds.");
                    break;
                }
                // Some readers sleep when they have nothing to do. Their clock then stops, and the reports come
                // late. A command keeps them awake.
                api.ping();
            }
        } finally {
            // The reader takes the interval only together with the flag for regular reports. So restore that
            // first, and then the original flags.
            api.setDiagConfig(original.flags | NurApi.DIAG_CFG_NOTIFY_PERIODIC, original.interval);
            api.setDiagConfig(original.flags, original.interval);
        }
    }

    private static void showReport(NurRespDiagGetReport report) {
        System.out.println("  Running for:   " + seconds(report.uptime) + " s, radio on for "
                + seconds(report.rfActiveTime) + " s");
        if (report.temperature != NO_TEMPERATURE) {
            System.out.println("  Temperature:   " + report.temperature + " C");
        }
        System.out.println("  Warnings:      temperature "
                + yesNo(report, NurApi.DIAG_REPORT_TEMP_HIGH | NurApi.DIAG_REPORT_TEMP_OVER)
                + ", low voltage " + yesNo(report, NurApi.DIAG_REPORT_LOWVOLT));
        System.out.println("  Tags found:    " + report.invTags + ", collisions " + report.invColl);
        System.out.println("  Tags read:     " + report.readTags + ", failed " + report.readErrors);
        System.out.println("  Tags written:  " + report.writeTags + ", failed " + report.writeErrors);
        System.out.println("  Reader errors: antenna " + report.antennaErrors + ", hardware " + report.hwErrors
                + ", temperature or voltage " + report.errorConds);
    }

    private static String yesNo(NurRespDiagGetReport report, int flags) {
        return (report.flags & flags) != 0 ? "yes" : "no";
    }

    /** NurApi gives a time of more than 24 days as a negative number. After 49 days it starts from 0 again. */
    private static long seconds(long milliseconds) {
        return (milliseconds & 0xFFFFFFFFL) / 1000;
    }
}
