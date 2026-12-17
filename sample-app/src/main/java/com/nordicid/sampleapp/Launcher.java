package com.nordicid.sampleapp;

import javafx.application.Application;

/**
 * Starts {@link SampleApp} from a development environment or a start script.
 *
 * <p>They have JavaFX on the class path. Java then refuses to start a main class that extends {@link Application},
 * so this one does not.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(SampleApp.class, args);
    }
}
