package com.nordicid.sampleapp;

import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.ui.MainController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

/** Starts the Brady Java sample application. */
public class SampleApp extends Application {
    private final ReaderSession session = new ReaderSession();

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(SampleApp.class.getResource("ui/main.fxml"));
        stage.setScene(new Scene(loader.load(), 1440, 900));
        loader.<MainController>getController().start(session);

        for (int size : new int[] {16, 32, 48, 256}) { // the system selects the best one for each place
            stage.getIcons().add(new Image(
                    SampleApp.class.getResource("ui/icon-" + size + ".png").toExternalForm()));
        }
        stage.setTitle("Brady Java sample application");
        stage.setMinWidth(1280);
        stage.setMinHeight(640);
        stage.show();
    }

    @Override
    public void stop() {
        session.close();
    }
}
