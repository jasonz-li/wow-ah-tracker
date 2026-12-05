package com.ahtracker.pricing;

import org.springframework.stereotype.Component;

/**
 * Decides whether a price is a good deal compared to its usual (baseline) price.
 * Pure logic: no database, no HTTP. That's what makes it easy to test.
 */
@Component
public class PriceSignalCalculator {

    /** How far from "usual" a price must be before we call it a deal. 10 = 10%. */
    static final double THRESHOLD_PERCENT = 10.0;

    /**
     * Example: usual 100c, today 80c -> -20.0% -> GOOD_TIME_TO_BUY.
     * Exactly +/-10% counts as a deal (<= and >=).
     */
    public PriceComparison compare(long currentPrice, long baselinePrice) {
        if (baselinePrice <= 0) {
            return new PriceComparison(0, PriceSignal.NOT_ENOUGH_DATA); // can't divide by 0
        }

        // 100.0 (not 100) keeps the decimals: whole-number division would turn -33.3% into -33%
        double percentDifference = (currentPrice - baselinePrice) * 100.0 / baselinePrice;

        PriceSignal signal;
        if (percentDifference <= -THRESHOLD_PERCENT) {
            signal = PriceSignal.GOOD_TIME_TO_BUY;
        } else if (percentDifference >= THRESHOLD_PERCENT) {
            signal = PriceSignal.GOOD_TIME_TO_SELL;
        } else {
            signal = PriceSignal.NORMAL;
        }
        return new PriceComparison(percentDifference, signal);
    }
}
