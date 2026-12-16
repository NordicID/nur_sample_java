package com.nordicid.sampleapp.reader;

import com.nordicid.nurapi.ACC_SENSOR_SOURCE;
import com.nordicid.nurapi.AccConfig;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.AntennaMapping;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.nurapi.NurRespReaderInfo;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * What the connected reader is and what it has. The window shows only the functions that the reader has.
 *
 * @param gpioCount   the number of GPIO pins, 0 if the reader has none
 * @param accessories the parts besides the RFID module, or {@link Accessories#NONE}
 */
public record ReaderDetails(String name, String serial, String firmware, String module, List<String> antennaNames,
                            int gpioCount, Accessories accessories) {
    /**
     * The parts that a handheld reader can have besides the RFID module.
     *
     * @param supported false if the reader has no accessories at all
     * @param battery   the level, such as {@code 78%}, or {@code N/A} if the reader does not tell it
     */
    public record Accessories(boolean supported, boolean barcodeReader, boolean distanceSensor, boolean vibrator,
                              String battery) {
        static final Accessories NONE = new Accessories(false, false, false, false, "N/A");
    }

    static ReaderDetails read(NurApi api) throws Exception {
        NurRespReaderInfo info = api.getReaderInfo();
        NurRespDevCaps capabilities = api.getDeviceCaps();
        List<String> antennaNames = Arrays.stream(api.getAntennaMapping()).map(antenna -> antenna.name).toList();
        return new ReaderDetails(info.name, info.serial, info.swVersion, capabilities.getModuleType(), antennaNames,
                capabilities.curCfgMaxGPIO, readAccessories(new AccessoryExtension(api)));
    }

    private static Accessories readAccessories(AccessoryExtension extension) {
        if (!extension.isSupported()) {
            return Accessories.NONE;
        }
        AccConfig config = valueOr(AccConfig.allocEmpty(), extension::getConfig);
        boolean distanceSensor = valueOr(false, () -> extension.accSensorEnumerate().stream()
                .anyMatch(sensor -> sensor.source == ACC_SENSOR_SOURCE.ToFSensor));
        String battery = valueOr(Accessories.NONE.battery(), () -> extension.getBatteryInfo().getPercentageString());
        return new Accessories(true, config.hasImagerScanner(), distanceSensor, config.hasVibrator(), battery);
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
