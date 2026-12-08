package com.ahtracker.snapshot;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SalesTrackerTest {

    private static final int HOUSE = 110;
    private static final long LINEN = 2589, PEACEBLOOM = 2447;
    private static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");

    private final SalesTracker tracker = new SalesTracker();

    private static Listing auction(long id, long itemId, long qty, boolean longTimeLeft) {
        return new Listing(id, itemId, qty, 100, longTimeLeft);
    }

    @Test
    void firstSnapshotHasNothingToCompareWith() {
        var estimate = tracker.record(HOUSE, T0, List.of(auction(1, LINEN, 5, true)));

        assertThat(estimate.window()).isZero();
        assertThat(estimate.soldByItem()).isEmpty();
    }

    @Test
    void auctionsThatVanishWithHoursLeftCountAsSold() {
        tracker.record(HOUSE, T0, List.of(
                auction(1, LINEN, 5, true),        // LONG, gone next hour: sold
                auction(2, LINEN, 3, false),       // SHORT, gone next hour: may have expired, ignored
                auction(3, PEACEBLOOM, 20, true),  // commodity stack, 8 bought out of it
                auction(4, PEACEBLOOM, 10, true))); // still there, untouched

        var estimate = tracker.record(HOUSE, T0.plus(Duration.ofHours(1)), List.of(
                auction(3, PEACEBLOOM, 12, true),
                auction(4, PEACEBLOOM, 10, true),
                auction(5, LINEN, 7, true)));      // new listing: not a sale

        assertThat(estimate.window()).isEqualTo(Duration.ofHours(1));
        assertThat(estimate.soldByItem()).containsOnly(
                org.assertj.core.api.Assertions.entry(LINEN, 5L),
                org.assertj.core.api.Assertions.entry(PEACEBLOOM, 8L));
    }

    @Test
    void tooLongBetweenSnapshotsMeansNoGuess() {
        tracker.record(HOUSE, T0, List.of(auction(1, LINEN, 5, true)));

        // 3 hours later a LONG (2-12h) auction could simply have expired
        var estimate = tracker.record(HOUSE, T0.plus(Duration.ofHours(3)), List.of());

        assertThat(estimate.window()).isZero();
        assertThat(estimate.soldByItem()).isEmpty();
    }

    @Test
    void housesAreTrackedSeparately() {
        tracker.record(HOUSE, T0, List.of(auction(1, LINEN, 5, true)));
        tracker.record(113, T0, List.of(auction(2, LINEN, 5, true)));

        var estimate = tracker.record(113, T0.plus(Duration.ofHours(1)), List.of(auction(2, LINEN, 5, true)));

        assertThat(estimate.soldByItem()).isEmpty();   // house 110's auction 1 isn't house 113's business
    }
}
