package com.ahtracker.pricing;

/** The green/red verdict shown to the user. */
public enum PriceSignal {
    /** Clearly cheaper than usual: 🟢 for a buyer. */
    GOOD_TIME_TO_BUY,
    /** Clearly more expensive than usual: a good moment to sell. */
    GOOD_TIME_TO_SELL,
    /** Within the normal range. */
    NORMAL,
    /** Not enough history yet to say what "usual" is. */
    NOT_ENOUGH_DATA
}
