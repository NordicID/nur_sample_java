package com.nordicid.sampleapp.eventlog;

import com.nordicid.nurapi.NurEventInventory;

/** Combines the events of an inventory, which come more than 10 times a second, to one line each second. */
final class InventorySummary {
    private static final int INTERVAL_MS = 1000;

    private long start;
    private int events;
    private int reads;
    private int rounds;
    private int collisions;

    /** @return the line that this event completes, or null if the second is not over */
    String add(NurEventInventory event, long now) {
        if (events == 0) {
            start = now;
        }
        events++;
        reads += event.tagsAdded;
        rounds += event.roundsDone;
        collisions += event.collisions;
        return now - start >= INTERVAL_MS ? end() : null;
    }

    /** @return the line of the events that have not been in one yet, or null if there are none */
    String end() {
        if (events == 0) {
            return null;
        }
        String line = "Reads %d, rounds %d, collisions %d".formatted(reads, rounds, collisions);
        events = 0;
        reads = 0;
        rounds = 0;
        collisions = 0;
        return line;
    }
}
