package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.nurapi.NurGPIOConfig;
import com.nordicid.nurapi.NurRespGPIOStatus;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Set;
import java.util.TreeSet;

/**
 * Shows the GPIO pins of the reader, reports changes of the inputs, and switches outputs.
 *
 * <p>Type commands while it runs. The sample switches an output only when you tell it to. <b>Check what is
 * wired to an output before you switch it.</b>
 *
 * <p><b>End it with the command quit</b>, which restores the outputs and the configuration. If you stop it in
 * another way, or the connection is lost, they stay changed until the reader restarts.
 *
 * <p>What you need: a reader with GPIO pins, such as a fixed reader. Handheld readers usually have none.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -Psample=Gpio
 * ./gradlew run --console=plain -Psample=Gpio --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Reference: <a href="https://nordicid.github.io/nur_nurapi_java/">NurApi documentation</a>,
 * {@link NurApi#setGPIOConfigure(NurGPIOConfig[])} and {@link NurApi#setGPIOStatus(int, boolean)}
 */
public class Gpio {
    private final NurApi api;

    private Gpio(NurApi api) {
        this.api = api;
    }

    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents() {
            @Override
            public void IOChangeEvent(NurEventIOChange event) {
                // Sensors and the trigger button of handheld readers use the same event.
                boolean pin = !event.sensor && event.source < NurApi.MAX_GPIO;
                System.out.println((pin ? pinName(event.source) : "Another source") + " changed to "
                        + (event.direction == 1 ? "on" : "off"));
            }
        });
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            if (api.getDeviceCaps().curCfgMaxGPIO == 0) {
                System.out.println("This reader has no GPIO pins.");
            } else {
                new Gpio(api).run();
            }
        } catch (Exception e) {
            System.out.println("Failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private void run() throws Exception {
        NurGPIOConfig[] original = api.getGPIOConfigure();
        try {
            showPins();
            readCommands();
        } finally {
            api.setGPIOConfigure(original); // for an output this includes its level, see switchOutputs()
        }
    }

    private void readCommands() throws Exception {
        System.out.println("Commands: show, watch (report changes of inputs), on 3, off 3, on 3 4,"
                + " quit (restores everything)");
        BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while ((line = keyboard.readLine()) != null) {
            String[] words = line.trim().toLowerCase().split("\\s+");
            switch (words[0]) {
                case "show":
                    showPins();
                    break;
                case "watch":
                    watchInputs();
                    break;
                case "on":
                case "off":
                    switchOutputs(words, words[0].equals("on"));
                    break;
                case "quit":
                    return;
                default:
                    System.out.println("Unknown command: " + line);
            }
        }
    }

    private void showPins() throws Exception {
        NurGPIOConfig[] config = api.getGPIOConfigure();
        for (int i = 0; i < config.length; i++) {
            if (config[i].available) {
                NurRespGPIOStatus status = api.getGPIOStatus(i);
                System.out.println(pinName(i) + ": " + typeName(config[i].type)
                        + (config[i].enabled ? ", enabled" : ", not enabled") + ", " + (status.state ? "on" : "off"));
            }
        }
    }

    /** Tells the reader to send an event when an input changes. The listener in main() gets it. */
    private void watchInputs() throws Exception {
        NurGPIOConfig[] config = api.getGPIOConfigure();
        for (NurGPIOConfig pin : config) {
            if (pin.available && pin.type == NurApi.GPIO_TYPE_INPUT) {
                pin.enabled = true;
                pin.edge = NurApi.GPIO_EDGE_BOTH; // when it goes on and when it goes off
                // With other actions, an input starts an inventory or reads a tag without your program.
                pin.action = NurApi.GPIO_ACT_NOTIFY;
            }
        }
        api.setGPIOConfigure(config);
        System.out.println("Waiting for changes of the inputs. You can still type commands.");
    }

    private void switchOutputs(String[] words, boolean state) throws Exception {
        NurGPIOConfig[] config = api.getGPIOConfigure();
        Set<Integer> pins = new TreeSet<>();
        for (int i = 1; i < words.length; i++) {
            int pin = words[i].matches("[1-8]") ? Integer.parseInt(words[i]) - 1 : -1;
            if (pin < 0 || !config[pin].available || config[pin].type != NurApi.GPIO_TYPE_OUTPUT) {
                System.out.println("Not an output: " + words[i]);
                return;
            }
            pins.add(pin);
            // Switching an output that is not enabled fails with error 5, invalid parameter. It gets a level as
            // soon as it is enabled. For an output, the edge is this level and not an edge, so set it too. With
            // the old value, "off" could switch the output on for a moment.
            config[pin].enabled = true;
            config[pin].edge = state ? NurApi.GPIO_EDGE_RISING : NurApi.GPIO_EDGE_FALLING;
        }
        if (pins.isEmpty()) {
            System.out.println("Give the number of an output, such as: on 3");
            return;
        }
        api.setGPIOConfigure(config);

        if (pins.size() == 1) {
            // Takes the number of one pin, where 0 is GPIO1. NurApi has constants for them, such as NurApi.GPIO1.
            api.setGPIOStatusEx(pins.iterator().next(), state);
        } else {
            // Takes a mask with one bit for each pin, and switches them at the same time. The lowest bit is GPIO1.
            int mask = 0;
            for (int pin : pins) {
                mask |= 1 << pin;
            }
            api.setGPIOStatus(mask, state);
        }
        showPins();
    }

    private static String pinName(int index) {
        return "GPIO" + (index + 1);
    }

    private static String typeName(int type) {
        switch (type) {
            case NurApi.GPIO_TYPE_INPUT:
                return "input";
            case NurApi.GPIO_TYPE_OUTPUT:
                return "output";
            default:
                return "special function " + type; // such as an LED, a beeper or an antenna switch
        }
    }
}
