package com.ahtracker.api;

/** Thrown when we have no price data for an item id. Turned into HTTP 404 by ApiExceptionHandler. */
public class ItemNotFoundException extends RuntimeException {

    public ItemNotFoundException(long itemId) {
        super("No price data for item " + itemId);
    }
}
