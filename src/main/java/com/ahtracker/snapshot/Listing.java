package com.ahtracker.snapshot;

/**
 * One thing for sale on the auction house, boiled down to what the price math needs.
 * Commodities (stacks of cloth, herbs, ...) and gear (one item per auction) both
 * become a Listing, so the same aggregation works for both.
 *
 * @param auctionId   Blizzard's id for this auction, used to notice when it disappears
 *                    (0 = unknown: the listing is ignored by the sales estimate)
 * @param unitPrice   price of ONE item, in copper (1 gold = 10,000 copper)
 * @param hoursLeftAtLeast2 true when Blizzard says LONG or VERY_LONG (2+ hours left), so if it
 *                    vanishes before the next hourly snapshot it can't have simply expired
 */
public record Listing(long auctionId, long itemId, long quantity, long unitPrice, boolean hoursLeftAtLeast2) {

    /** A listing without auction details (tests, and code that only needs prices). */
    public Listing(long itemId, long quantity, long unitPrice) {
        this(0, itemId, quantity, unitPrice, false);
    }

    /** Blizzard's time_left buckets: SHORT (&lt;30m), MEDIUM (30m-2h), LONG (2-12h), VERY_LONG (12-48h). */
    public static boolean atLeastTwoHours(String timeLeft) {
        return "LONG".equals(timeLeft) || "VERY_LONG".equals(timeLeft);
    }
}
