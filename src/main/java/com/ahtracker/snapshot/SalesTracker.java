package com.ahtracker.snapshot;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Estimates how many of each item actually SOLD between two snapshots of a house.
 *
 * Blizzard's API only shows what's for sale, never what sold. But every auction
 * has an id and a "time left" bucket, so we compare this hour's auctions with
 * last hour's:
 * <ul>
 *   <li>An auction that had 2+ hours left (LONG / VERY_LONG) and is gone an hour
 *       later can't have expired: someone bought it (or the seller cancelled it).</li>
 *   <li>A commodity stack that got smaller: someone bought part of it.</li>
 *   <li>Auctions that had under 2 hours left and vanished are ignored: they may
 *       just have expired unsold.</li>
 * </ul>
 * So it's an estimate: it misses some sales (short auctions) and counts
 * cancellations as sales, but it tells "sells all the time" apart from "nobody buys this".
 *
 * Only the previous snapshot per house is kept, in memory, as three sorted
 * arrays (~200k auctions per house would be ~30 MB as a HashMap of objects,
 * ~5 MB as arrays). After a restart the first snapshot has nothing to compare
 * with, which is fine: it just counts as "not tracked".
 */
@Component
public class SalesTracker {

    /** Longer than this between snapshots and a LONG auction could have expired, so we don't guess. */
    static final Duration MAX_GAP = Duration.ofHours(2);

    /** What one house looked like last time, sorted by auction id so we can binary-search it. */
    private record HouseState(Instant lastModified, long[] auctionIds, long[] itemIds, long[] quantities,
                              boolean[] longTimeLeft) {}

    private final Map<Integer, HouseState> previous = new ConcurrentHashMap<>();

    /**
     * Compares a new snapshot with the previous one of the same house, then
     * remembers the new one for next time.
     *
     * @return units sold per item, and how much time that covers (zero = not tracked)
     */
    public SalesEstimate record(int houseId, Instant lastModified, List<Listing> listings) {
        HouseState now = toState(lastModified, listings);
        HouseState before = previous.put(houseId, now);

        if (before == null) {
            return SalesEstimate.NOT_TRACKED;
        }
        Duration gap = Duration.between(before.lastModified(), lastModified);
        if (gap.isNegative() || gap.isZero() || gap.compareTo(MAX_GAP) > 0) {
            return SalesEstimate.NOT_TRACKED;
        }

        Map<Long, Long> sold = new HashMap<>();
        for (int i = 0; i < before.auctionIds().length; i++) {
            int j = Arrays.binarySearch(now.auctionIds(), before.auctionIds()[i]);
            long gone;
            if (j < 0) {
                // Gone completely: only a sale if it couldn't have expired
                gone = before.longTimeLeft()[i] ? before.quantities()[i] : 0;
            } else {
                // Still there but smaller: part of the stack was bought
                gone = Math.max(0, before.quantities()[i] - now.quantities()[j]);
            }
            if (gone > 0) {
                sold.merge(before.itemIds()[i], gone, Long::sum);
            }
        }
        return new SalesEstimate(gap, sold);
    }

    /** Forget every house (tests start from a clean slate). */
    public void forgetAll() {
        previous.clear();
    }

    private static HouseState toState(Instant lastModified, List<Listing> listings) {
        List<Listing> known = listings.stream()
                .filter(l -> l.auctionId() != 0)
                .sorted(Comparator.comparingLong(Listing::auctionId))
                .toList();
        int n = known.size();
        long[] ids = new long[n], items = new long[n], qty = new long[n];
        boolean[] longLeft = new boolean[n];
        for (int i = 0; i < n; i++) {
            Listing l = known.get(i);
            ids[i] = l.auctionId();
            items[i] = l.itemId();
            qty[i] = l.quantity();
            longLeft[i] = l.hoursLeftAtLeast2();
        }
        return new HouseState(lastModified, ids, items, qty, longLeft);
    }

    /**
     * @param window  time between the two snapshots compared (zero = no estimate this time)
     * @param soldByItem item id -> units sold in that window
     */
    public record SalesEstimate(Duration window, Map<Long, Long> soldByItem) {
        static final SalesEstimate NOT_TRACKED = new SalesEstimate(Duration.ZERO, Map.of());
    }
}
