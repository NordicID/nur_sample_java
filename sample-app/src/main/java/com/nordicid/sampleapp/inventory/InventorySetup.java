package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurSetup;

/**
 * How the reader runs the inventory rounds.
 *
 * @param q       the number of answering slots is 2 to the power of this. 0 lets the reader select it.
 * @param session the session of the Gen2 protocol, from 0 to 3
 * @param rounds  the rounds for each result. 0 lets the reader select it.
 * @param target  one of the {@code NurApi.INVTARGET_*} values
 */
public record InventorySetup(int q, int session, int rounds, int target) {
    private static final int FLAGS = NurApi.SETUP_INVQ | NurApi.SETUP_INVSESSION | NurApi.SETUP_INVROUNDS
            | NurApi.SETUP_INVTARGET;

    public static InventorySetup read(NurApi api) throws Exception {
        NurSetup setup = api.getModuleSetup(FLAGS);
        return new InventorySetup(setup.inventoryQ, setup.inventorySession, setup.inventoryRounds,
                setup.inventoryTarget);
    }

    public void write(NurApi api) throws Exception {
        NurSetup setup = new NurSetup();
        setup.inventoryQ = q;
        setup.inventorySession = session;
        setup.inventoryRounds = rounds;
        setup.inventoryTarget = target;
        api.setModuleSetup(setup, FLAGS);
    }
}
