package com.nordicid.sampleapp.ui;

import javafx.scene.chart.XYChart;

import java.util.ArrayList;
import java.util.List;

/** Draws measurements in a line chart, also when some of them are missing. */
final class ChartLines {
    private ChartLines() {
    }

    /**
     * Makes the lines for measurements that were made at equal intervals. A line chart cannot have gaps, so each
     * part without a gap is a line of its own.
     *
     * @param values   the measurements, with null for a missing one
     * @param interval the time between two measurements, in the unit of the time axis
     */
    static List<XYChart.Series<Number, Number>> of(List<Integer> values, double interval) {
        List<XYChart.Series<Number, Number>> lines = new ArrayList<>();
        boolean newLine = true;
        for (int i = 0; i < values.size(); i++) {
            Integer value = values.get(i);
            if (value != null) {
                if (newLine) {
                    lines.add(new XYChart.Series<>());
                }
                lines.get(lines.size() - 1).getData().add(new XYChart.Data<>(i * interval, value));
            }
            newLine = value == null;
        }
        return lines;
    }
}
