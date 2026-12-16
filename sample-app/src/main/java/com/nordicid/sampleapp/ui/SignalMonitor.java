package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApiErrors;
import com.nordicid.nurapi.NurApiException;
import com.nordicid.nurapi.NurRespReadData;
import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.tag.TagAccess;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Objects;

import static com.nordicid.sampleapp.ui.Nodes.addRow;

/** Measures the signal strength of one tag again and again, and draws the last measurements. */
final class SignalMonitor {
    private static final int MAX_MEASUREMENTS = 60;
    /** Leaves time for other commands between the measurements. */
    private static final Duration PAUSE = Duration.millis(100);

    private final ReaderSession session;
    private final Label currentLabel;
    private final LineChart<Number, Number> chart;
    private final Label averageValue;
    private final Label minValue;
    private final Label maxValue;
    private final PauseTransition pause = new PauseTransition(PAUSE);

    /** The last measurements in dBm, with null where the tag did not answer. */
    private final List<Integer> measurements = new ArrayList<>();
    /** The tag to measure, or null if the monitor is stopped. */
    private byte[] epc;

    SignalMonitor(ReaderSession session, Label currentLabel, LineChart<Number, Number> chart, NumberAxis timeAxis,
                  GridPane grid) {
        this.session = session;
        this.currentLabel = currentLabel;
        this.chart = chart;
        timeAxis.setUpperBound(MAX_MEASUREMENTS - 1);
        averageValue = addRow(grid, "Average", "");
        minValue = addRow(grid, "Min", "");
        maxValue = addRow(grid, "Max", "");
        pause.setOnFinished(event -> measure());
    }

    void start(byte[] tagEpc) {
        epc = tagEpc;
        measurements.clear();
        show();
        measure();
    }

    void stop() {
        epc = null;
        pause.stop();
    }

    private void measure() {
        byte[] measuredEpc = epc;
        // Without the flag to start continuous tracing, the reader measures only once.
        session.run(api -> api.traceTagByEpc(measuredEpc, measuredEpc.length, 0))
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    if (epc == measuredEpc) { // otherwise the monitor has been stopped or started again
                        handle(result, failure);
                    }
                }));
    }

    private void handle(NurRespReadData result, Throwable failure) {
        if (failure != null && !isRadioError(failure)) {
            stop();
            currentLabel.setText(TagAccess.explain(failure));
            return;
        }
        measurements.add(failure == null ? result.rssi : null);
        if (measurements.size() > MAX_MEASUREMENTS) {
            measurements.remove(0);
        }
        show();
        pause.playFromStart();
    }

    /** The reader works, but the tag did not answer. */
    private static boolean isRadioError(Throwable failure) {
        return failure instanceof NurApiException e && e.error != NurApiErrors.TR_NOT_CONNECTED;
    }

    private void show() {
        Integer current = measurements.isEmpty() ? null : measurements.get(measurements.size() - 1);
        currentLabel.setText(current == null ? "Not in range" : current + " dBm");

        IntSummaryStatistics statistics =
                measurements.stream().filter(Objects::nonNull).mapToInt(Integer::intValue).summaryStatistics();
        boolean any = statistics.getCount() > 0;
        averageValue.setText(any ? Math.round(statistics.getAverage()) + " dBm" : "");
        minValue.setText(any ? statistics.getMin() + " dBm" : "");
        maxValue.setText(any ? statistics.getMax() + " dBm" : "");
        chart.getData().setAll(lines());
    }

    /** A line chart cannot have gaps, so each part without a gap is a line of its own. */
    private List<XYChart.Series<Number, Number>> lines() {
        List<XYChart.Series<Number, Number>> lines = new ArrayList<>();
        boolean newLine = true;
        for (int i = 0; i < measurements.size(); i++) {
            Integer rssi = measurements.get(i);
            if (rssi != null) {
                if (newLine) {
                    lines.add(new XYChart.Series<>());
                }
                lines.get(lines.size() - 1).getData().add(new XYChart.Data<>(i, rssi));
            }
            newLine = rssi == null;
        }
        return lines;
    }
}
