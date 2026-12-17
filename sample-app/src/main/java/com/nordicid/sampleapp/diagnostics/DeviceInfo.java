package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.AccessoryExtension;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespReaderInfo;
import com.nordicid.nurapi.NurRespRegionInfo;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads what the reader tells about its hardware, firmware and region. The methods return the values by their names,
 * in words for the user.
 */
public final class DeviceInfo {
    private DeviceInfo() {
    }

    /** Reads the values of the RFID module, which every reader has. */
    public static Map<String, String> readModule(NurApi api) throws Exception {
        NurRespReaderInfo info = api.getReaderInfo();
        Map<String, String> firmware = api.getFwInfo();
        Map<String, String> values = new LinkedHashMap<>();
        values.put("Module serial", info.serial);
        values.put("Hardware version", info.hwVersion);
        values.put("Firmware", firmware.getOrDefault("VER", info.swVersion));
        values.put("Firmware date", firmware.getOrDefault("DATE", "Not available"));
        values.put("Region", describe(api.getRegionInfo()));
        values.put("FCC ID", info.fccId);
        return values;
    }

    /** Reads the values that only a reader with accessories has. */
    public static Map<String, String> readHandheld(AccessoryExtension accessories) throws Exception {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("Model", accessories.getConfig().getDeviceType());
        values.put("Handheld firmware", accessories.getFwVersion().getApplicationVersion());
        return values;
    }

    static String describe(NurRespRegionInfo region) {
        return String.format(Locale.ROOT, "%s, %d channels from %.3f MHz", region.name, region.channelCount,
                region.baseFrequency / 1000.0);
    }
}
