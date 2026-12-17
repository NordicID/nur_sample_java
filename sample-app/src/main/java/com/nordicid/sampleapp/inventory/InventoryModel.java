package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurTag;
import com.nordicid.sampleapp.inventory.InventorySnapshot.Statistics;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects the results of an inventory.
 *
 * <p>The results come on a thread of NurApi many times a second, which is too often to update a window for each one.
 * So the window does not listen to this class. It takes a {@link #snapshot} a few times a second instead.
 *
 * <p>The methods take the current time in milliseconds, so that tests do not need to wait.
 */
public final class InventoryModel {
    private static final int SPEED_WINDOW_MS = 2000;

    private record Result(long time, int reads) {
    }

    private final Map<String, TagRecord> tags = new LinkedHashMap<>(); // in the order in which they were found
    private final Deque<Result> recentResults = new ArrayDeque<>();
    private int reads;
    private int rounds;
    private int tagsInLastResult;
    private int collisions;
    private int q;
    private double topTagsPerSecond;
    private long allFoundInMs;

    private boolean fastId;
    private boolean running;
    private long startedAt;
    /** The running time before {@link #startedAt}. */
    private long earlierMs;

    /** Forgets the tags and the statistics. A running inventory goes on. */
    public synchronized void clear(long now) {
        tags.clear();
        recentResults.clear();
        reads = 0;
        rounds = 0;
        tagsInLastResult = 0;
        collisions = 0;
        q = 0;
        topTagsPerSecond = 0;
        allFoundInMs = 0;
        earlierMs = 0;
        startedAt = now;
    }

    /** Forgets one tag, for example because it has got another EPC. */
    public synchronized void remove(String epc) {
        tags.remove(epc);
    }

    /** @param withFastId whether the reader uses FastID, see {@link TagIdentity} */
    synchronized void start(boolean withFastId, long now) {
        fastId = withFastId;
        running = true;
        startedAt = now;
    }

    synchronized void stop(long now) {
        earlierMs = elapsed(now);
        running = false;
        recentResults.clear(); // the speed is now 0
    }

    /** Adds one result of the reader. */
    synchronized void add(List<NurTag> found, int roundsDone, int collisionCount, int usedQ, long now) {
        for (NurTag tag : found) {
            TagIdentity identity = TagIdentity.of(tag, fastId);
            TagRecord known = tags.get(identity.epc());
            if (known == null) {
                allFoundInMs = elapsed(now);
            }
            tags.put(identity.epc(), known == null
                    ? TagRecord.first(identity, tag, now) : known.seenAgain(identity, tag, now));
        }
        int readsSince = found.stream().mapToInt(NurTag::getUpdateCount).sum();
        reads += readsSince;
        rounds += roundsDone;
        tagsInLastResult = found.size();
        collisions = collisionCount;
        q = usedQ;
        recentResults.add(new Result(now, readsSince));
        topTagsPerSecond = Math.max(topTagsPerSecond, tagsPerSecond(now));
    }

    public synchronized InventorySnapshot snapshot(long now) {
        long elapsed = elapsed(now);
        double average = elapsed == 0 ? 0 : reads * 1000.0 / elapsed;
        return new InventorySnapshot(List.copyOf(tags.values()), new Statistics(reads, rounds, tagsInLastResult,
                collisions, q, tagsPerSecond(now), average, topTagsPerSecond, elapsed, allFoundInMs));
    }

    private long elapsed(long now) {
        return running ? earlierMs + now - startedAt : earlierMs;
    }

    private double tagsPerSecond(long now) {
        while (!recentResults.isEmpty() && recentResults.peek().time() <= now - SPEED_WINDOW_MS) {
            recentResults.remove();
        }
        return recentResults.stream().mapToInt(Result::reads).sum() * 1000.0 / SPEED_WINDOW_MS;
    }
}
