package com.nordicid.sampleapp;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/** Starts the Brady Java sample application. */
public class SampleApp extends Application {
    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new Label("Brady Java sample application")));
        stage.show();
    }
}
