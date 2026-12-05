package com.ahtracker.pricing;

/**
 * How today's price compares to the usual price.
 *
 * @param percentDifference e.g. -18.5 means "18.5% cheaper than usual"
 * @param signal            the verdict
 */
public record PriceComparison(double percentDifference, PriceSignal signal) {}
