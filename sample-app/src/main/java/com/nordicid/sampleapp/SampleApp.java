package com.nordicid.sampleapp;

import com.nordicid.sampleapp.reader.ReaderSession;
import com.nordicid.sampleapp.ui.MainController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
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

        stage.setTitle("Brady Java sample application");
        stage.setMinWidth(1000);
        stage.setMinHeight(640);
        stage.show();
    }

    @Override
    public void stop() {
        session.close();
    }
}
