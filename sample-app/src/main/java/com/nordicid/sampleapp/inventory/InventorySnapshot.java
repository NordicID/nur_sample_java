package com.nordicid.sampleapp.inventory;

import java.util.List;

/** The tags and the statistics at one moment. */
public record InventorySnapshot(List<TagRecord> tags, Statistics statistics) {
    /**
     * Statistics of the inventory.
     *
     * @param reads                how many times any tag has been read
     * @param rounds               the inventory rounds of the reader in which it found tags
     * @param tagsInLastResult     the tags in the last result of the reader
     * @param collisions           how many times tags answered at the same time, in the last result
     * @param q                    the Q value that the reader used last
     * @param tagsPerSecond        reads per second during the last two seconds
     * @param averageTagsPerSecond reads per second during the whole inventory
     * @param topTagsPerSecond     the highest value of {@code tagsPerSecond}
     * @param elapsedMs            how long the inventory has run
     * @param allFoundInMs         how long it had run when it found the last new tag
     */
    public record Statistics(int reads, int rounds, int tagsInLastResult, int collisions, int q, double tagsPerSecond,
                             double averageTagsPerSecond, double topTagsPerSecond, long elapsedMs, long allFoundInMs) {
    }
}
