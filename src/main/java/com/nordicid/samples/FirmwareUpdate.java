package com.nordicid.samples;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurBinFileType;
import com.nordicid.nurapi.NurEventProgrammingProgress;
import com.nordicid.nurapi.NurRespVersions;
import com.nordicid.samples.common.ReaderConnection;
import com.nordicid.samples.common.ReaderEvents;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.List;

/**
 * Updates the firmware of the NUR module in the reader from a file.
 *
 * <p><b>Keep the power and the connection on during the update.</b> It takes up to two minutes. If it is
 * interrupted, the reader cannot read tags, but it can still be connected. Run the sample again to repair it.
 *
 * <p>The sample checks that the file is for the reader, and asks before it changes anything. It also accepts
 * an older version than the installed one. <b>It cannot notice a damaged file</b>, such as an incomplete
 * download, so compare the size that it shows with the published file.
 *
 * <p>What you need: a reader, and an application firmware file (.bin) for its NUR module. Nordic ID publishes
 * them at <a href="https://github.com/NordicID/nur_firmware">github.com/NordicID/nur_firmware</a>.
 *
 * <p>Run it with the file, here for the reader on USB and for another one:
 * <pre>
 * ./gradlew run --console=plain -q -Psample=FirmwareUpdate --args="MOD_NUR3_APP_v17.1-I.bin"
 * ./gradlew run --console=plain -q -Psample=FirmwareUpdate --args="tcp://192.168.1.110 MOD_NUR3_APP_v17.1-I.bin"
 * </pre>
 *
 * <p>Guide: <a href="https://nordicid.github.io/nur_nurapi_java/viewer.html#updating-firmware">
 * Updating firmware</a>
 */
public class FirmwareUpdate {
    /** The modes of the module, as {@link NurApi#getMode()} returns them. */
    private static final String APPLICATION = "A";
    private static final String BOOTLOADER = "B";

    private static final int RESTART_TIMEOUT_S = 60;

    public static void main(String[] args) {
        List<String> arguments = ReaderConnection.withoutReader(args);
        if (arguments.isEmpty() || !new File(arguments.get(0)).isFile()) {
            System.out.println(arguments.isEmpty() ? "Give the firmware file as an argument."
                    : "File not found: " + new File(arguments.get(0)).getAbsolutePath());
            return;
        }
        String file = arguments.get(0);

        NurApi api = ReaderConnection.open(args, new ProgressEvents(), 1);
        if (api == null) {
            return; // open() has printed the reason
        }

        try {
            if (checkFile(api, file) && confirm()) {
                update(api, file);
            }
        } catch (Exception e) {
            System.out.println("Failed, nothing was changed: " + e);
        } finally {
            api.dispose();
        }
    }

    /** Checks that the file is for this reader, and shows the versions. */
    private static boolean checkFile(NurApi api, String file) throws Exception {
        String module = api.getFwInfo().get("MODULE");
        NurBinFileType firmware;
        try {
            firmware = api.checkNurFwBinaryFile(file, module);
        } catch (Exception e) {
            // This check does not use the reader, so the reason is always the file. A damaged one can cause other
            // exceptions than NurApiException.
            System.out.println("This file is not firmware for the module " + module + " of this reader,"
                    + " or it is damaged.");
            return false;
        }
        // The other type is the bootloader. It is seldom updated, and a failure there cannot be repaired this way.
        if (firmware.fwType != NurApi.NUR_BINTYPE_L2APP) {
            System.out.println("This file is not application firmware.");
            return false;
        }

        // The primary version is the one of the running firmware. In the bootloader, that is the bootloader.
        NurRespVersions versions = api.getVersions();
        if (!versions.isApplicationMode) {
            System.out.println("The reader is in its bootloader, probably because an update was interrupted.");
        }
        System.out.println("Module:    " + module);
        System.out.println("Installed: "
                + (versions.isApplicationMode ? versions.primaryVersion : versions.secondaryVersion + ", incomplete?"));
        System.out.println("File:      " + firmware.getVersion() + ", " + new File(file).length() + " bytes");
        return true;
    }

    private static boolean confirm() throws Exception {
        System.out.println("Keep the power and the connection on until the update is ready.");
        System.out.println("Type yes to start it:");
        String answer = new BufferedReader(new InputStreamReader(System.in)).readLine();
        if (answer == null || !answer.trim().equalsIgnoreCase("yes")) {
            System.out.println("Nothing was changed.");
            return false;
        }
        return true;
    }

    private static void update(NurApi api, String file) {
        try {
            // The application cannot overwrite itself, so the bootloader must run during the update.
            System.out.println("Starting the bootloader");
            switchMode(api, BOOTLOADER);
            api.programApplicationFile(file);
            System.out.println("Starting the new firmware");
            switchMode(api, APPLICATION);
            System.out.println("Ready. The reader has the version " + api.getVersions().primaryVersion);
        } catch (Exception e) {
            System.out.println("The update failed: " + e);
            System.out.println("The reader may be in its bootloader now, where it cannot read tags."
                    + " Run this sample again to repair it.");
            System.out.println("If the reader is not found, switch its power off and on, and check if its port has a"
                    + " new name. If the update fails again, download the file again.");
        }
    }

    /** Restarts the module in the given mode if needed, and connects again. */
    private static void switchMode(NurApi api, String mode) throws Exception {
        long end = System.currentTimeMillis() + RESTART_TIMEOUT_S * 1000;
        while (true) {
            Exception cause = null;
            try {
                // A reader on USB disappears when its module restarts, and comes back after some seconds.
                if (!api.isConnected()) {
                    api.disconnect(); // ends the threads of the lost connection, or connect() fails
                    api.connect();
                }
                if (api.getMode().equals(mode)) {
                    return;
                }
                if (mode.equals(BOOTLOADER)) {
                    api.enterBootLoader();
                } else {
                    api.exitBootLoader();
                }
            } catch (Exception e) {
                cause = e; // usually the reader is not back yet, so try again
            }
            if (System.currentTimeMillis() > end) {
                throw new Exception("The reader did not start its "
                        + (mode.equals(BOOTLOADER) ? "bootloader" : "application") + " in time"
                        + (cause == null ? "" : ": " + cause.getMessage()), cause);
            }
            Thread.sleep(1000);
        }
    }

    private static class ProgressEvents extends ReaderEvents {
        private int shownPercent = -1;

        @Override
        public void programmingProgressEvent(NurEventProgrammingProgress event) {
            if (event.error != 0) {
                return; // programApplicationFile() throws an exception with the same error
            }
            // There can be an event for every page, which is too many to show.
            int percent = (event.currentPage + 1) * 100 / event.totalPages / 10 * 10;
            if (percent != shownPercent) {
                shownPercent = percent;
                System.out.println("Programming " + percent + " %");
            }
        }
    }
}
