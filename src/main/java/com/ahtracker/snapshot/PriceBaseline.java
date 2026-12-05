package com.ahtracker.snapshot;

/**
 * The "usual" market price of an item over a time window.
 *
 * @param averageMarketPrice average of the stored market prices, or null if there are none
 * @param dataPoints         how many snapshots that average is based on
 */
public record PriceBaseline(Long averageMarketPrice, int dataPoints) {}
