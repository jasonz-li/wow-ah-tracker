package com.ahtracker.snapshot;

/**
 * The summary of one item in one snapshot. All prices in copper.
 *
 * @param minPrice      cheapest unit price: what you'd pay right now
 * @param avgPrice      quantity-weighted average unit price
 * @param medianPrice   quantity-weighted median: the "middle" price, not fooled by
 *                      one absurd listing the way the average is
 * @param totalQuantity units for sale across all listings
 */
public record ItemPriceStats(long itemId, long minPrice, long avgPrice, long medianPrice, long totalQuantity) {}
