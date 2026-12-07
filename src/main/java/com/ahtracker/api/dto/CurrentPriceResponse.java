package com.ahtracker.api.dto;

import com.ahtracker.pricing.PriceSignal;

import java.time.Instant;

/**
 * Answer to GET /items/{id}/current?house=113. All prices in copper (1g = 10,000c),
 * and all of them from that one auction house.
 *
 * @param asOf     when Blizzard generated the snapshot these prices come from
 * @param vs7Days  today's market price compared to the last 7 days
 * @param vs30Days today's market price compared to the last 30 days
 * @param vendor   vendor vs auction house, or null if we don't have the item's details yet
 */
public record CurrentPriceResponse(
        long itemId,
        int auctionHouseId,
        String name,
        String quality,
        Instant asOf,
        long minPrice,
        long marketPrice,
        long medianPrice,
        long totalQuantity,
        Comparison vs7Days,
        Comparison vs30Days,
        VendorComparison vendor
) {
    /**
     * @param usualPrice        average market price over the window (null if no data)
     * @param dataPoints        how many snapshots that average uses
     * @param percentDifference e.g. -18.5 = 18.5% cheaper than usual
     */
    public record Comparison(Long usualPrice, int dataPoints, double percentDifference, PriceSignal signal) {}

    /**
     * @param auctionHouseAfterCut what you'd actually get per unit on the AH, after Blizzard's 5% cut
     * @param extraCopper          how much more per unit the better option pays
     */
    public record VendorComparison(long vendorSellPrice, long auctionHouseAfterCut,
                                   SellChannel bestPlaceToSell, long extraCopper) {}

    public enum SellChannel { AUCTION_HOUSE, VENDOR }
}
