package com.nordicid.sampleapp.eventlog;

import com.nordicid.nurapi.NurEventInventory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class InventorySummaryTest {
    private final InventorySummary summary = new InventorySummary();

    @Test
    void combinesEventsOfOneSecond() {
        assertNull(summary.add(event(5, 1, 0), 10_000));
        assertNull(summary.add(event(6, 1, 2), 10_500));
        assertEquals("Reads 15, rounds 4, collisions 3", summary.add(event(4, 2, 1), 11_000));
        assertNull(summary.add(event(1, 1, 0), 11_100), "the next line starts from 0");
    }

    @Test
    void endGivesWhatIsLeft() {
        summary.add(event(5, 1, 0), 10_000);
        assertEquals("Reads 5, rounds 1, collisions 0", summary.end());
        assertNull(summary.end());
    }

    private static NurEventInventory event(int tags, int rounds, int collisions) {
        NurEventInventory event = new NurEventInventory();
        event.tagsAdded = tags;
        event.roundsDone = rounds;
        event.collisions = collisions;
        return event;
    }
}
