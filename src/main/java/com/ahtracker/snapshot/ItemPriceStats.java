package com.ahtracker.snapshot;

/**
 * The summary of one item in one snapshot. All prices in copper.
 *
 * @param minPrice      cheapest unit price
 * @param marketPrice   price of the cheapest 10% of units: our best guess at what
 *                      the item really sells for (used for price signals)
 * @param avgPrice      quantity-weighted average unit price
 * @param medianPrice   quantity-weighted median of everything listed
 * @param totalQuantity units for sale across all listings
 */
public record ItemPriceStats(long itemId, long minPrice, long marketPrice, long avgPrice,
                             long medianPrice, long totalQuantity) {}
