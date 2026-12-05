package com.ahtracker.snapshot;

import com.ahtracker.battlenet.dto.CommoditiesResponse.CommodityAuction;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * Turns ~160,000 raw listings into one summary row per item (~9,400 rows).
 * Pure logic, no database or HTTP, so it is easy to unit test.
 */
@Component
public class SnapshotAggregator {

    // ------------------------------------------------------------------------
    // YOUR TURN: implement aggregate().
    //
    // Input: every listing in a snapshot. Each listing has
    // item().id(), unitPrice() (copper, per unit) and quantity().
    // Output: one ItemPriceStats per distinct item id, where
    // minPrice = the lowest unitPrice among that item's listings
    // totalQuantity = sum of quantity
    // avgPrice = quantity-WEIGHTED average:
    // sum(unitPrice * quantity) / totalQuantity
    // (a listing of 200 units counts 200 times, not once)
    // medianPrice = call weightedMedian(listingsForThatItem) below,
    // already written for you
    //
    // Steps:
    // 1. Group the listings by item id (a Map<Long, List<CommodityAuction>>).
    // A plain for-loop is fine; Collectors.groupingBy is the stream way.
    // 2. For each group, work out the four numbers and build an ItemPriceStats.
    // 3. Return them all as a List (order doesn't matter).
    //
    // Check yourself: .\mvnw.cmd test -Dtest=SnapshotAggregatorTest
    // All tests green = done.
    // ------------------------------------------------------------------------
    public List<ItemPriceStats> aggregate(List<CommodityAuction> auctions) {
        Map<Long, List<CommodityAuction>> groups = new HashMap<>();
        for (CommodityAuction listing : auctions) {
            groups.computeIfAbsent(listing.item().id(), id -> new ArrayList<>()).add(listing);
        }
        List<ItemPriceStats> result = new ArrayList<>();
        for (Map.Entry<Long, List<CommodityAuction>> entry : groups.entrySet()) {
            long itemId = entry.getKey();
            long minPrice = Long.MAX_VALUE;
            long totalQuantity = 0;
            long totalCost = 0;

            for (CommodityAuction listing : entry.getValue()) {
                minPrice = Math.min(minPrice, listing.unitPrice());
                totalQuantity += listing.quantity();
                totalCost += listing.quantity() * listing.unitPrice();
            }

            long avgPrice = totalCost / totalQuantity;
            long medianPrice = weightedMedian(entry.getValue());
            long marketPrice = weightedPercentile(entry.getValue(), MARKET_PRICE_PERCENTILE);
            result.add(new ItemPriceStats(itemId, minPrice, marketPrice, avgPrice, medianPrice, totalQuantity));
        }
        return result;
    }

    /** "Market price" = price of the unit 10% of the way up the line, cheapest first. */
    static final double MARKET_PRICE_PERCENTILE = 0.10;

    /**
     * Quantity-weighted median: line every single unit up from cheapest to most
     * expensive and take the price of the one in the middle.
     * Example: 100c x1, 200c x3 -> units are [100, 200, 200, 200] -> median 200.
     */
    static long weightedMedian(List<CommodityAuction> listingsForOneItem) {
        return weightedPercentile(listingsForOneItem, 0.5);
    }

    /**
     * Same idea as the median, but stop at any fraction of the line instead of the
     * middle: 0.5 = median, 0.10 = the unit 10% of the way from the cheap end.
     */
    static long weightedPercentile(List<CommodityAuction> listingsForOneItem, double fraction) {
        List<CommodityAuction> sorted = listingsForOneItem.stream()
                .sorted(Comparator.comparingLong(CommodityAuction::unitPrice))
                .toList();

        long totalQuantity = sorted.stream().mapToLong(CommodityAuction::quantity).sum();
        // Position of the unit we want, counting from 1 (never less than the first unit)
        long target = Math.max(1, (long) Math.ceil(fraction * totalQuantity));

        long seen = 0;
        for (CommodityAuction listing : sorted) {
            seen += listing.quantity();
            if (seen >= target) {
                return listing.unitPrice();
            }
        }
        throw new IllegalArgumentException("weightedPercentile needs at least one listing");
    }
}
