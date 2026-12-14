package com.nordicid.samples;

import com.nordicid.nurapi.AntennaMapping;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespDevCaps;
import com.nordicid.nurapi.NurSetup;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

/**
 * Shows the radio settings of the reader, changes two of them, and restores them.
 *
 * <p>The changes last until the reader restarts. To keep them, an application calls
 * {@link NurApi#storeSetup(int)}. This sample does not, so the saved settings stay as they are.
 *
 * <p>What you need: a reader. Tags are not needed.
 *
 * <p>Run it, with the reader on USB or with another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=Settings
 * ./gradlew run --console=plain -q -Psample=Settings --args="tcp://192.168.1.110"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#module-information-and-settings">
 * Module information and settings</a>
 */
public class Settings {
    /** How much less than full power the sample uses. */
    private static final int POWER_REDUCTION_DB = 10;

    public static void main(String[] args) {
        NurApi api = ReaderConnection.open(args, new ReaderEvents());
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            System.out.println("Current settings");
            showSettings(api);
            changeSettings(api);
        } catch (Exception e) {
            System.out.println("Failed: " + e);
        } finally {
            api.dispose();
        }
    }

    private static void showSettings(NurApi api) throws Exception {
        NurRespDevCaps caps = api.getDeviceCaps();
        NurSetup setup = api.getModuleSetup();

        // The level is not the power but how much less than full power it is: level 0 is full power.
        int dbm = caps.maxTxdBm - setup.txLevel * caps.txAttnStep;
        System.out.println("  Power:     " + dbm + " dBm (level " + setup.txLevel + ")");
        if (caps.hasRfProfile()) {
            System.out.println("  Profile:   " + setup.rfProfile);
        } else {
            System.out.println("  Link:      " + setup.linkFreq + " Hz");
        }
        System.out.println("  Inventory: Q " + setup.inventoryQ + ", session " + setup.inventorySession
                + ", rounds " + setup.inventoryRounds);
        for (AntennaMapping antenna : api.getAntennaMapping()) {
            System.out.println("  Antenna:   " + antenna.name
                    + (api.isAntennaEnabled(antenna.antennaId) ? " on" : " off"));
        }
    }

    private static void changeSettings(NurApi api) throws Exception {
        NurRespDevCaps caps = api.getDeviceCaps();

        // getModuleSetup() returns an object that NurApi updates with every change. Copy the values to restore,
        // because the object itself soon has the new ones.
        NurSetup current = api.getModuleSetup();
        NurSetup original = new NurSetup();
        original.txLevel = current.txLevel;
        original.rfProfile = current.rfProfile;
        original.linkFreq = current.linkFreq;

        NurSetup changed = new NurSetup();
        changed.txLevel = Math.min(POWER_REDUCTION_DB / caps.txAttnStep, caps.txSteps - 1);

        // The reader uses only the fields that the flags name, so the others can stay empty.
        int flags = NurApi.SETUP_TXLEVEL;
        if (caps.hasRfProfile()) {
            // The profile selects the speed and the robustness of the radio link in one setting.
            changed.rfProfile = original.rfProfile == NurApi.RFPROFILE_ROBUST
                    ? NurApi.RFPROFILE_NOMINAL : NurApi.RFPROFILE_ROBUST;
            flags |= NurApi.SETUP_RFPROFILE;
        } else {
            // Older readers have no profiles, but separate settings such as the link frequency.
            changed.linkFreq = original.linkFreq == NurApi.LINK_FREQUENCY_256000
                    ? NurApi.LINK_FREQUENCY_320000 : NurApi.LINK_FREQUENCY_256000;
            flags |= NurApi.SETUP_LINKFREQ;
        }

        try {
            api.setModuleSetup(changed, flags);
            System.out.println("Changed settings");
            showSettings(api);
        } finally {
            api.setModuleSetup(original, flags);
        }
        System.out.println("Restored settings");
        showSettings(api);
    }
}
