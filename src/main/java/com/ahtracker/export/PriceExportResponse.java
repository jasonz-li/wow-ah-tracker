package com.ahtracker.export;

import java.time.Instant;
import java.util.List;

/**
 * Answer to GET /prices/export?house=113: the newest price of every item in that
 * auction house, in one go.
 *
 * @param snapshotTime when Blizzard generated these prices (the addon can show "prices from 20 min ago")
 */
public record PriceExportResponse(int auctionHouseId, Instant snapshotTime, int itemCount, List<ExportedPrice> items) {}
