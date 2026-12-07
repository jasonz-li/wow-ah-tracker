package com.ahtracker.api.dto;

import com.ahtracker.snapshot.PricePoint;

import java.util.List;

/** Answer to GET /items/{id}/history: one point per stored snapshot, oldest first. */
public record PriceHistoryResponse(long itemId, int auctionHouseId, String name, int days, List<PricePoint> points) {}
