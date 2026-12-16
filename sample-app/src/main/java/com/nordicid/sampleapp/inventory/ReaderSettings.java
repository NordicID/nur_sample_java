package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurSetup;
import com.nordicid.nurapi.RssiFilter;

/**
 * The radio settings of the reader that the application can change. They last until the reader restarts, unless they
 * are stored in it with {@link NurApi#storeSetup(int)}.
 *
 * <p>{@link NurApi#getModuleSetup()} returns an object that NurApi changes later, so this class copies the values.
 *
 * @param txLevel         how much less than full power the reader sends, in steps. 0 is full power.
 * @param antennaMask     a bit for each antenna that is in use
 * @param selectedAntenna the only antenna to use, or {@link NurApi#ANTENNAID_AUTOSELECT} for all in the mask
 * @param powerSave       one of the {@code NurApi.AUTOPER_*} values
 * @param sleepAfterMs    how long the reader waits before it sleeps, or 0 for never. Not all readers have this.
 */
public record ReaderSettings(int txLevel, int rfProfile, int antennaMask, int selectedAntenna,
                             RssiRange inventoryRssi, RssiRange readRssi, RssiRange writeRssi,
                             int readTimeoutMs, int writeTimeoutMs, int powerSave, int sleepAfterMs) {
    /** The signal strengths in dBm that the reader accepts. 0 means no limit. */
    public record RssiRange(int min, int max) {
        private static RssiRange of(RssiFilter filter) {
            return filter == null ? new RssiRange(0, 0) : new RssiRange(filter.min, filter.max);
        }

        private RssiFilter toFilter() {
            return new RssiFilter(min, max);
        }
    }

    public static ReaderSettings read(NurApi api) throws Exception {
        // The sleep time is not in SETUP_ALL, and only some readers have it.
        int sleepTime = api.getDeviceCaps().hasSleep()
                ? api.getModuleSetup(NurApi.SETUP_TO_SLEEP_TIME).toSleepTime : 0;
        NurSetup setup = api.getModuleSetup();
        return new ReaderSettings(setup.txLevel, setup.rfProfile, setup.antennaMaskEx, setup.selectedAntenna,
                RssiRange.of(setup.inventoryRssiFilter), RssiRange.of(setup.readRssiFilter),
                RssiRange.of(setup.writeRssiFilter), setup.readTimeout, setup.writeTimeout, setup.periodSetup,
                sleepTime);
    }

    /** Writes the settings that are different from the earlier ones. */
    public void write(NurApi api, ReaderSettings earlier) throws Exception {
        int flags = changesFrom(earlier);
        if (flags != 0) {
            api.setModuleSetup(toSetup(), flags);
        }
    }

    /** The flags tell the reader which settings to use. It ignores the others, so it does not matter if it has them. */
    int changesFrom(ReaderSettings earlier) {
        return flag(txLevel != earlier.txLevel, NurApi.SETUP_TXLEVEL)
                | flag(rfProfile != earlier.rfProfile, NurApi.SETUP_RFPROFILE)
                | flag(antennaMask != earlier.antennaMask, NurApi.SETUP_ANTMASKEX)
                | flag(selectedAntenna != earlier.selectedAntenna, NurApi.SETUP_SELECTEDANT)
                | flag(!inventoryRssi.equals(earlier.inventoryRssi), NurApi.SETUP_INVRSSIFILTER)
                | flag(!readRssi.equals(earlier.readRssi), NurApi.SETUP_READRSSIFILTER)
                | flag(!writeRssi.equals(earlier.writeRssi), NurApi.SETUP_WRITERSSIFILTER)
                | flag(readTimeoutMs != earlier.readTimeoutMs, NurApi.SETUP_READTIMEOUT)
                | flag(writeTimeoutMs != earlier.writeTimeoutMs, NurApi.SETUP_WRITETIMEOUT)
                | flag(powerSave != earlier.powerSave, NurApi.SETUP_AUTOPERIOD)
                | flag(sleepAfterMs != earlier.sleepAfterMs, NurApi.SETUP_TO_SLEEP_TIME);
    }

    private static int flag(boolean changed, int flag) {
        return changed ? flag : 0;
    }

    private NurSetup toSetup() {
        NurSetup setup = new NurSetup();
        setup.txLevel = txLevel;
        setup.rfProfile = rfProfile;
        setup.antennaMaskEx = antennaMask;
        setup.selectedAntenna = selectedAntenna;
        setup.inventoryRssiFilter = inventoryRssi.toFilter();
        setup.readRssiFilter = readRssi.toFilter();
        setup.writeRssiFilter = writeRssi.toFilter();
        setup.readTimeout = readTimeoutMs;
        setup.writeTimeout = writeTimeoutMs;
        setup.periodSetup = powerSave;
        setup.toSleepTime = sleepAfterMs;
        return setup;
    }
}
