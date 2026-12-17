package com.nordicid.sampleapp.ui;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.util.converter.IntegerStringConverter;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/** Small helpers that several parts of the window use. */
final class Nodes {
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault());

    private Nodes() {
    }

    /** A hidden node must also not take space. */
    static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /** Shows a text, or hides the label if there is none. */
    static void showText(Label label, String text) {
        label.setText(text);
        setShown(label, text != null);
    }

    /** Shows a message of a command in a label, in red if it is a problem. */
    static void showMessage(Label label, String text, boolean problem) {
        label.setText(text);
        label.getStyleClass().setAll("label", problem ? "problem" : "help");
    }

    /** @param style the style class of the badge, such as {@code badge-success} */
    static void showBadge(Label badge, String text, String style) {
        badge.setText(text);
        badge.getStyleClass().setAll("label", style);
    }

    static String formatTime(long milliseconds) {
        return TIME.format(Instant.ofEpochMilli(milliseconds));
    }

    /** Shows the result of a command of the reader when it comes, or a message that says why it failed. */
    static <T> void showResult(CompletableFuture<T> command, Consumer<T> show, Label message, String problem) {
        command.whenComplete((result, failure) -> Platform.runLater(() -> {
            if (failure == null) {
                show.accept(result);
            } else {
                showMessage(message, problem + ": " + failure.getMessage(), true);
            }
        }));
    }

    static Label helpLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("help");
        label.setWrapText(true);
        return label;
    }

    /** Adds a row with a name and a value to a grid, and returns the label of the value. */
    static Label addRow(GridPane grid, String name, String value) {
        Label valueLabel = new Label(value);
        grid.addRow(grid.getRowCount(), helpLabel(name), valueLabel);
        return valueLabel;
    }

    /** Replaces the rows of a grid. */
    static void showRows(GridPane grid, Map<String, String> rows) {
        grid.getChildren().clear();
        rows.forEach((name, value) -> addRow(grid, name, value));
    }

    /** Adds a column to a table whose rows do not change. */
    static <R> void addColumn(TableView<R> table, String title, double width, Function<R, Object> value) {
        TableColumn<R, Object> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        table.getColumns().add(column);
    }

    /** Sets the limits of a spinner, and makes it ignore text that is not a number. */
    static void setUpSpinner(Spinner<Integer> spinner, int min, int max, int step) {
        IntegerSpinnerValueFactory values = new IntegerSpinnerValueFactory(min, max);
        values.setAmountToStepBy(step);
        values.setConverter(new IntegerStringConverter() {
            @Override
            public Integer fromString(String text) {
                try {
                    return Integer.valueOf(text.trim());
                } catch (NumberFormatException e) {
                    spinner.getEditor().setText(toString(values.getValue())); // or the wrong text would stay
                    return values.getValue();
                }
            }
        });
        spinner.setValueFactory(values);
    }
}
