package com.ahtracker.snapshot;

import com.ahtracker.battlenet.dto.CommoditiesResponse.CommodityAuction;
import com.ahtracker.battlenet.dto.CommoditiesResponse.ItemRef;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Run: .\mvnw.cmd test -Dtest=SnapshotAggregatorTest */
class SnapshotAggregatorTest {

    private final SnapshotAggregator aggregator = new SnapshotAggregator();
    private long nextListingId = 1;

    private CommodityAuction listing(long itemId, long unitPrice, long quantity) {
        return new CommodityAuction(nextListingId++, new ItemRef(itemId), quantity, unitPrice, "LONG");
    }

    private ItemPriceStats statsFor(List<ItemPriceStats> all, long itemId) {
        return all.stream().filter(s -> s.itemId() == itemId).findFirst()
                .orElseThrow(() -> new AssertionError("no stats for item " + itemId));
    }

    @Test
    void emptySnapshotGivesNoRows() {
        assertThat(aggregator.aggregate(List.of())).isEmpty();
    }

    @Test
    void summarisesOneItem() {
        // 1 unit at 100c, 3 units at 200c
        List<ItemPriceStats> result = aggregator.aggregate(List.of(
                listing(5, 100, 1),
                listing(5, 200, 3)));

        assertThat(result).containsExactly(
                // min 100, market 100 (cheapest 10% of 4 units = unit #1),
                // avg (100*1 + 200*3) / 4 = 175, median 200, quantity 4
                new ItemPriceStats(5, 100, 100, 175, 200, 4));
    }

    @Test
    void keepsItemsSeparate() {
        List<ItemPriceStats> result = aggregator.aggregate(List.of(
                listing(1, 50, 10),
                listing(2, 900, 1),
                listing(1, 70, 10)));

        assertThat(result).hasSize(2);
        assertThat(statsFor(result, 1)).isEqualTo(new ItemPriceStats(1, 50, 50, 60, 50, 20));
        assertThat(statsFor(result, 2)).isEqualTo(new ItemPriceStats(2, 900, 900, 900, 900, 1));
    }

    @Test
    void medianIgnoresOneAbsurdListingButAverageDoesNot() {
        // 100 units at 10c, plus one troll listing at 999,999c
        List<ItemPriceStats> result = aggregator.aggregate(List.of(
                listing(7, 10, 100),
                listing(7, 999_999, 1)));

        ItemPriceStats s = statsFor(result, 7);
        assertThat(s.medianPrice()).isEqualTo(10);   // still the honest price
        assertThat(s.avgPrice()).isEqualTo(9_910);   // dragged up ~1000x by one listing
    }

    @Test
    void marketPriceIgnoresOneTinyCheapListingAndStaleExpensiveStock() {
        // 1 unit at 1c (a troll/undercut), 99 units at 100c, then 100 units stuck at 500c
        List<ItemPriceStats> result = aggregator.aggregate(List.of(
                listing(9, 1, 1),
                listing(9, 100, 99),
                listing(9, 500, 100)));

        ItemPriceStats s = statsFor(result, 9);
        assertThat(s.minPrice()).isEqualTo(1);       // fooled by the single 1c unit
        assertThat(s.marketPrice()).isEqualTo(100);  // unit #20 of 200: the real going rate
        assertThat(s.medianPrice()).isEqualTo(100);  // unit #100 of 200
    }
}
