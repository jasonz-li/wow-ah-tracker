package com.ahtracker.snapshot;

import java.time.Instant;

/** One item's prices at one moment in time (one row of its price history). Copper. */
public record PricePoint(Instant time, long minPrice, long marketPrice, long medianPrice, long totalQuantity) {}
