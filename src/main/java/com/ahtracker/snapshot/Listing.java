package com.ahtracker.snapshot;

/**
 * One thing for sale on the auction house, boiled down to what the price math needs.
 * Commodities (stacks of cloth, herbs, ...) and gear (one item per auction) both
 * become a Listing, so the same aggregation works for both.
 *
 * @param unitPrice price of ONE item, in copper (1 gold = 10,000 copper)
 */
public record Listing(long itemId, long quantity, long unitPrice) {}
