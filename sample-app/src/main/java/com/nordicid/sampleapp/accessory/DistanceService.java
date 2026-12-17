package com.nordicid.sampleapp.accessory;

import com.nordicid.nurapi.ACC_SENSOR_FILTER_FLAG;
import com.nordicid.nurapi.ACC_SENSOR_MODE_FLAG;
import com.nordicid.nurapi.ACC_SENSOR_SOURCE;
import com.nordicid.nurapi.AccSensorConfig;
import com.nordicid.nurapi.AccSensorFilter;
import com.nordicid.nurapi.AccSensorRangeData;
import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurEventIOChange;
import com.nordicid.sampleapp.reader.ReaderAddress;
import com.nordicid.sampleapp.reader.ReaderSession;

import java.util.concurrent.CompletableFuture;

/**
 * Uses the distance sensor of a handheld reader.
 *
 * <p>The reader can compare the distance with two limits itself. It then sends an {@code IOChangeEvent} when an
 * object is detected or gone, see {@link #isDistanceEvent}. It can also send the distance all the time, as
 * {@code onRangeData} events. The {@link ReaderSession} passes on both.
 *
 * <p>The reader keeps the settings of the sensor when the connection ends. This class remembers the earlier ones,
 * and {@link #release} writes them back.
 */
public final class DistanceService {
    private static final ACC_SENSOR_SOURCE SENSOR = ACC_SENSOR_SOURCE.ToFSensor;

    private final ReaderSession session;

    // These belong to the worker thread of the session.
    private ReaderAddress address;
    /** The settings before this class changed them, or null if it has not. */
    private Settings original;

    private record Settings(AccSensorConfig config, AccSensorFilter filter) {
        static Settings read(AccessoryExtension accessories) throws Exception {
            return new Settings(accessories.accSensorGetConfig(SENSOR), accessories.accSensorGetFilter(SENSOR));
        }

        void write(AccessoryExtension accessories) throws Exception {
            accessories.accSensorSetFilter(SENSOR, filter);
            accessories.accSensorSetConfig(config);
        }
    }

    public DistanceService(ReaderSession session) {
        this.session = session;
        session.addStatusListener(status -> {
            // After a lost connection, the same reader still has the settings of this class.
            if (status.isConnected() && !status.address().equals(address)) {
                address = status.address();
                original = null;
            }
        });
        session.addClosingListener(this::release);
    }

    /** Makes the sensor detect objects, and also send the distance all the time if {@code stream} is true. */
    public CompletableFuture<Void> detect(DistanceLimits limits, boolean stream) {
        return session.runAccessory(accessories -> {
            Settings settings = Settings.read(accessories);
            if (original == null) {
                original = Settings.read(accessories);
            }
            settings.filter.setFilterFlag(ACC_SENSOR_FILTER_FLAG.Range);
            settings.filter.rangeThreshold.lo = limits.nearMm();
            settings.filter.rangeThreshold.hi = limits.goneMm();
            settings.config.setModeFlag(ACC_SENSOR_MODE_FLAG.Gpio);
            if (stream) {
                settings.config.setModeFlag(ACC_SENSOR_MODE_FLAG.Stream);
            } else {
                settings.config.clearModeFlag(ACC_SENSOR_MODE_FLAG.Stream);
            }
            settings.write(accessories);
            return null;
        });
    }

    /** Gives the sensor the settings that it had before {@link #detect}. */
    public CompletableFuture<Void> release() {
        return session.runAccessory(accessories -> {
            if (original != null) {
                original.write(accessories);
                original = null;
            }
            return null;
        });
    }

    /** Measures the distance once, in millimetres. */
    public CompletableFuture<Integer> measure() {
        return session.runAccessory(accessories ->
                ((AccSensorRangeData) accessories.accSensorGetValue(SENSOR)).range);
    }

    /** Tells the events of this sensor from those of the GPIO pins and the trigger. Direction 1 means detected. */
    public static boolean isDistanceEvent(NurEventIOChange event) {
        return event.sensor && event.source == SENSOR.getNumVal();
    }
}
