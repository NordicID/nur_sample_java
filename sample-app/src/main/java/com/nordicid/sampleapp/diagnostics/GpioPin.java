package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurGPIOConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * A GPIO pin of the reader.
 *
 * @param index the number of the pin in NurApi, where 0 is GPIO 1
 * @param type  one of the {@code NurApi.GPIO_TYPE_*} values
 */
public record GpioPin(int index, int type, boolean on) {

    public static List<GpioPin> readAll(NurApi api) throws Exception {
        NurGPIOConfig[] config = api.getGPIOConfigure();
        List<GpioPin> pins = new ArrayList<>();
        for (int i = 0; i < config.length; i++) {
            if (config[i].available) {
                pins.add(new GpioPin(i, config[i].type, api.getGPIOStatus(i).state));
            }
        }
        return pins;
    }

    /** Switches an output. The new level lasts until the reader restarts. */
    public void switchTo(NurApi api, boolean newLevel) throws Exception {
        NurGPIOConfig[] config = api.getGPIOConfigure();
        // The reader refuses to switch an output that is not enabled. An output gets a level as soon as it is
        // enabled, and the edge tells which one.
        config[index].enabled = true;
        config[index].edge = newLevel ? NurApi.GPIO_EDGE_RISING : NurApi.GPIO_EDGE_FALLING;
        api.setGPIOConfigure(config);
        api.setGPIOStatusEx(index, newLevel);
    }

    public boolean isOutput() {
        return type == NurApi.GPIO_TYPE_OUTPUT;
    }

    /** The name of a pin on the reader, where the numbers start from 1. */
    public static String name(int index) {
        return "GPIO " + (index + 1);
    }

    public String typeName() {
        return switch (type) {
            case NurApi.GPIO_TYPE_INPUT -> "Input";
            case NurApi.GPIO_TYPE_OUTPUT -> "Output";
            case NurApi.GPIO_TYPE_RFIDON, NurApi.GPIO_TYPE_RFIDREAD -> "RFID light";
            case NurApi.GPIO_TYPE_BEEPER -> "Beeper";
            case NurApi.GPIO_TYPE_ANTCTL1, NurApi.GPIO_TYPE_ANTCTL2 -> "Antenna control";
            default -> "Special";
        };
    }
}
