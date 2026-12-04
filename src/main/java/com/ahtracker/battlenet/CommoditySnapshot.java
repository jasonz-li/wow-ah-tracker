package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.CommoditiesResponse.CommodityAuction;

import java.time.Instant;
import java.util.List;

/**
 * One fetch of the commodities endpoint.
 * {@code lastModified} comes from the HTTP Last-Modified header: it tells us when
 * Blizzard actually regenerated the data, which matters in Phase 2 for not storing
 * the same snapshot twice.
 */
public record CommoditySnapshot(Instant lastModified, List<CommodityAuction> auctions) {}
