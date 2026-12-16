package com.nordicid.sampleapp.ui;

import com.nordicid.nurapi.NurApi;
import com.nordicid.sampleapp.inventory.TagFilter;
import com.nordicid.sampleapp.inventory.TagFilter.Mode;
import com.nordicid.sampleapp.tag.MemoryBank;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.List;

import static com.nordicid.sampleapp.ui.Nodes.showText;

/** The filters that limit the inventory to some of the tags. */
public class FiltersController {
    private static final int MAX_ADDRESS = 100_000;

    @FXML
    private VBox rowList;
    @FXML
    private Label problemLabel;
    @FXML
    private Button addButton;

    private final List<FilterRow> rows = new ArrayList<>();
    private final ReadOnlyObjectWrapper<List<TagFilter>> filters = new ReadOnlyObjectWrapper<>(List.of());

    /** The controls of one filter. */
    private final class FilterRow extends HBox {
        private final ComboBox<Mode> mode = new ComboBox<>();
        private final ComboBox<MemoryBank> bank = new ComboBox<>();
        private final Spinner<Integer> address = new Spinner<>();
        private final TextField mask = new TextField();

        FilterRow() {
            super(12);
            mode.getItems().setAll(Mode.values());
            mode.setValue(Mode.INCLUDE);
            mode.setAccessibleText("Include or exclude");
            bank.getItems().setAll(MemoryBank.values());
            bank.setValue(MemoryBank.EPC);
            bank.setAccessibleText("Memory bank");
            Nodes.setUpSpinner(address, 0, MAX_ADDRESS, 1);
            address.getValueFactory().setValue(MemoryBank.EPC_START_BITS);
            address.setPrefWidth(90);
            address.setAccessibleText("Address in bits");
            mask.setPromptText("Mask, such as E280");
            mask.setPrefWidth(220);
            mask.getStyleClass().add("mono");
            mask.setAccessibleText("Mask in hexadecimal");

            Button remove = new Button(null, new FontIcon(FontAwesomeSolid.TIMES));
            remove.setAccessibleText("Remove filter");
            remove.setOnAction(event -> removeFilter(this));

            setAlignment(Pos.CENTER_LEFT);
            getChildren().addAll(mode, new Label("tags with"), bank, new Label("from bit"), address,
                    new Label("equal to"), mask, remove);

            bank.valueProperty().addListener((property, before, now) ->
                    address.getValueFactory().setValue(now == MemoryBank.EPC ? MemoryBank.EPC_START_BITS : 0));
            mode.valueProperty().addListener(property -> update());
            bank.valueProperty().addListener(property -> update());
            address.valueProperty().addListener(property -> update());
            mask.textProperty().addListener(property -> update());
        }

        TagFilter toFilter() {
            return new TagFilter(mode.getValue(), bank.getValue(), address.getValue(), mask.getText().trim());
        }
    }

    @FXML
    private void initialize() {
        update();
    }

    /** The filters that are complete. */
    ReadOnlyObjectProperty<List<TagFilter>> filtersProperty() {
        return filters.getReadOnlyProperty();
    }

    @FXML
    private void addFilter() {
        FilterRow row = new FilterRow();
        rows.add(row);
        rowList.getChildren().add(row);
        update();
        row.mask.requestFocus();
    }

    private void removeFilter(FilterRow row) {
        rows.remove(row);
        rowList.getChildren().remove(row);
        update();
    }

    private void update() {
        List<TagFilter> complete = new ArrayList<>();
        String problem = null;
        for (FilterRow row : rows) {
            try {
                complete.add(row.toFilter());
            } catch (IllegalArgumentException e) {
                problem = e.getMessage() + " Until then it is not used.";
            }
        }
        showText(problemLabel, problem);
        addButton.setDisable(rows.size() == NurApi.MAX_FILTERS);
        filters.set(List.copyOf(complete));
    }
}
