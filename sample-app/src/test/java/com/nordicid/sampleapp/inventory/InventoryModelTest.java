package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;
import com.nordicid.sampleapp.inventory.InventorySnapshot.Statistics;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryModelTest {
    private static final String EPC_A = "112233445566778899AABBCC";
    private static final String EPC_B = "112233445566778899AABBDD";

    private final InventoryModel model = new InventoryModel();

    @Test
    void combinesTheReadsOfATag() throws Exception {
        model.start(false, 1000);
        model.add(List.of(tag(EPC_A, -50)), 1, 0, 4, 1100);
        model.add(List.of(tag(EPC_A, -56), tag(EPC_B, -70)), 1, 0, 4, 1200);
        model.add(List.of(tag(EPC_A, -44)), 1, 0, 4, 1300);

        List<TagRecord> tags = model.snapshot(1300).tags();
        assertEquals(List.of(EPC_A, EPC_B), tags.stream().map(TagRecord::epc).toList());
        TagRecord tag = tags.get(0);
        assertEquals(3, tag.reads());
        assertEquals(-44, tag.rssi());
        assertEquals(-50, tag.averageRssi(), 0.001);
        assertEquals(-56, tag.minRssi());
        assertEquals(-44, tag.maxRssi());
        assertEquals(1100, tag.firstSeen());
        assertEquals(1300, tag.lastSeen());
    }

    @Test
    void addsAndKeepsTheTid() throws Exception {
        String tid = "E28011B02000000000000001";
        model.start(false, 0);
        model.add(List.of(tag(EPC_A, -50)), 1, 0, 4, 100);
        model.start(true, 1000);
        model.add(List.of(tag(EPC_A + tid, -50)), 1, 0, 4, 1100);
        model.add(List.of(tag(EPC_A, -50)), 1, 0, 4, 1200);

        List<TagRecord> tags = model.snapshot(1200).tags();
        assertEquals(1, tags.size());
        assertEquals(tid, tags.get(0).tid());
    }

    @Test
    void calculatesTheSpeed() throws Exception {
        model.start(false, 0);
        for (int time = 100; time <= 4000; time += 100) {
            model.add(List.of(tag(EPC_A, -50), tag(EPC_B, -50)), 1, 0, 4, time);
        }

        Statistics atEnd = model.snapshot(4000).statistics();
        assertEquals(20, atEnd.tagsPerSecond(), 0.001);
        assertEquals(20, atEnd.averageTagsPerSecond(), 0.001);
        assertEquals(20, atEnd.topTagsPerSecond(), 0.001);

        Statistics laterWithoutTags = model.snapshot(8000).statistics();
        assertEquals(0, laterWithoutTags.tagsPerSecond(), 0.001);
        assertEquals(10, laterWithoutTags.averageTagsPerSecond(), 0.001);
        assertEquals(20, laterWithoutTags.topTagsPerSecond(), 0.001);
    }

    @Test
    void countsOnlyTheTimeWhenRunning() throws Exception {
        model.start(false, 1000);
        model.add(List.of(tag(EPC_A, -50)), 1, 0, 4, 1200);
        model.stop(2000);
        model.start(false, 10000);
        model.add(List.of(tag(EPC_A, -50), tag(EPC_B, -50)), 2, 3, 5, 10500);
        model.stop(11000);

        Statistics statistics = model.snapshot(20000).statistics();
        assertEquals(2000, statistics.elapsedMs());
        assertEquals(1500, statistics.allFoundInMs());
        assertEquals(3, statistics.reads());
        assertEquals(3, statistics.rounds());
        assertEquals(2, statistics.tagsInLastResult());
        assertEquals(3, statistics.collisions());
        assertEquals(5, statistics.q());
    }

    @Test
    void clearStartsAgainFromZero() throws Exception {
        model.start(false, 0);
        model.add(List.of(tag(EPC_A, -50)), 1, 1, 4, 500);
        model.clear(1000);

        assertEquals(new InventorySnapshot(List.of(), new Statistics(0, 0, 0, 0, 0, 0, 0, 0, 200, 0)),
                model.snapshot(1200));
    }

    private static NurTag tag(String epc, int rssi) throws Exception {
        return new NurTag(0, rssi, 50, 866300, 0x3000, 0, 0, NurApi.hexStringToByteArray(epc));
    }
}
