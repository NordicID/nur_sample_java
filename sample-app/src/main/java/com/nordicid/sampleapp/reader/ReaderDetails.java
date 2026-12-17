package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.ACC_SENSOR_SOURCE;
import com.nordicid.nurapi.AccBattery;
import com.nordicid.nurapi.AccConfig;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.nurapi.NurRespReaderInfo;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * What the connected reader is and what it has. The window shows only the functions that the reader has.
 *
 * @param name        the name of the reader. For a handheld reader it can be changed, and usually has the model in it.
 * @param serial      the serial number of the RFID module, which a handheld reader has inside
 * @param gpioCount   the number of GPIO pins, 0 if the reader has none
 * @param capabilities what the RFID module can do
 * @param accessories the parts besides the RFID module, or {@link Accessories#NONE}
 */
public record ReaderDetails(String name, String serial, String firmware, String module, List<String> antennaNames,
                            int gpioCount, NurRespDevCaps capabilities, Accessories accessories) {
    /**
     * The parts that a handheld reader can have besides the RFID module.
     *
     * @param supported false if the reader has no accessories at all
     * @param battery   the charge in words, such as {@code 78%}
     */
    public record Accessories(boolean supported, boolean barcodeReader, boolean distanceSensor, boolean vibrator,
                              String battery) {
        private static final String BATTERY_UNKNOWN = "Not available";
        static final Accessories NONE = new Accessories(false, false, false, false, BATTERY_UNKNOWN);
    }

    static ReaderDetails read(NurApi api, AccessoryExtension extension) throws Exception {
        NurRespReaderInfo info = api.getReaderInfo();
        NurRespDevCaps capabilities = api.getDeviceCaps();
        List<String> antennaNames = Arrays.stream(api.getAntennaMapping()).map(antenna -> antenna.name).toList();

        String name = info.name;
        Accessories accessories = Accessories.NONE;
        if (extension.isSupported()) {
            AccConfig missing = AccConfig.allocEmpty();
            missing.name = info.name;
            AccConfig config = valueOr(missing, extension::getConfig);
            name = config.name;
            accessories = readAccessories(extension, config);
        }
        return new ReaderDetails(name, info.serial, info.swVersion, capabilities.getModuleType(), antennaNames,
                capabilities.curCfgMaxGPIO, capabilities, accessories);
    }

    private static Accessories readAccessories(AccessoryExtension extension, AccConfig config) {
        boolean distanceSensor = valueOr(false, () -> extension.accSensorEnumerate().stream()
                .anyMatch(sensor -> sensor.source == ACC_SENSOR_SOURCE.ToFSensor));
        String battery = valueOr(Accessories.BATTERY_UNKNOWN, () -> describe(extension.getBatteryInfo()));
        return new Accessories(true, config.hasImagerScanner(), distanceSensor, config.hasVibrator(), battery);
    }

    /** The charge of the battery in words, such as {@code 78%}. */
    public static String describe(AccBattery battery) {
        if (battery.percentage == AccessoryExtension.INTVALUE_NOT_VALID) {
            return battery.charging ? "Charging" : Accessories.BATTERY_UNKNOWN; // some readers do not know both
        }
        return battery.getPercentageString() + (battery.charging ? ", charging" : "");
    }

    /** A reader answers with an error if it does not have a part. That must not prevent using the other parts. */
    private static <T> T valueOr(T missing, Callable<T> command) {
        try {
            return command.call();
        } catch (Exception e) {
            return missing;
        }
    }
}
