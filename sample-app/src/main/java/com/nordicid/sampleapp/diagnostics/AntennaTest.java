package com.nordicid.sampleapp.diagnostics;

import com.nordicid.nurapi.AntennaMapping;
import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurRespRegionInfo;
import com.nordicid.sampleapp.reader.ReaderSession;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Measures how much of the power comes back from each antenna that is in use, on each channel of the region.
 *
 * <p>A part of the power always comes back, and how much depends on the antenna. If it is much more than before, the
 * antenna or its cable can be broken or loose.
 *
 * <p>The test is one long command of the {@link ReaderSession}, so other commands wait until it ends.
 */
public final class AntennaTest {
    private final ReaderSession session;
    private volatile boolean stopped;

    /** @param powerDbm the power that came back */
    public record Measurement(String antenna, double frequencyMhz, double powerDbm) {
    }

    public AntennaTest(ReaderSession session) {
        this.session = session;
        session.addClosingListener(this::stop);
    }

    /**
     * @param results gets each measurement at once. It is called on the worker thread of the session.
     * @return true at the end, or false if the test was stopped before that
     */
    public CompletableFuture<Boolean> start(Consumer<Measurement> results) {
        stopped = false;
        return session.run(api -> {
            int selected = api.getSetupSelectedAntenna();
            try {
                measureAll(api, results);
            } finally {
                api.setSetupSelectedAntenna(selected);
            }
            return !stopped;
        });
    }

    /** Ends the test after the measurement that is going on. */
    public void stop() {
        stopped = true;
    }

    private void measureAll(NurApi api, Consumer<Measurement> results) throws Exception {
        NurRespRegionInfo region = api.getRegionInfo();
        int antennasInUse = api.getSetupAntennaMaskEx();
        for (AntennaMapping antenna : api.getAntennaMapping()) {
            if (stopped || (antennasInUse & 1 << antenna.antennaId) == 0) {
                continue;
            }
            api.setSetupSelectedAntenna(antenna.antennaId); // the reader measures only this one
            for (int channel = 0; channel < region.channelCount && !stopped; channel++) {
                int frequency = region.baseFrequency + channel * region.channelSpacing;
                results.accept(new Measurement(antenna.name, frequency / 1000.0, api.getReflectedPowerF(frequency)));
            }
        }
    }
}
