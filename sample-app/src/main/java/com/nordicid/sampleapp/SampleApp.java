package com.nordicid.sampleapp;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

/** Starts the Brady Java sample application. */
public class SampleApp extends Application {
    private static final double MIN_WIDTH = 1000;
    private static final double MIN_HEIGHT = 640;

    @Override
    public void start(Stage stage) throws IOException {
        Parent root = FXMLLoader.load(SampleApp.class.getResource("ui/main.fxml"));

        stage.setTitle("Brady Java sample application");
        stage.setScene(new Scene(root, 1440, 900));
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.show();
    }
}
