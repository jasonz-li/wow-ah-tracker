package com.ahtracker.export;

import com.ahtracker.config.CacheConfig;
import com.ahtracker.snapshot.Snapshot;
import com.ahtracker.snapshot.SnapshotRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Builds the bulk price export the addon updater downloads.
 * This is the endpoint we'll cache with Redis in Phase 5: it's big, it's asked
 * for often, and it only changes when a new snapshot arrives (about once an hour).
 */
@Service
public class PriceExportService {

    /** Same rule as the /current endpoint: about a day of history before "usual" means anything. */
    static final int MIN_DATA_POINTS = 24;

    /** Watch a house at least this long before claiming anything about how fast items sell. */
    static final Duration MIN_SALES_TRACKED = Duration.ofHours(12);

    /** Units per day, rounded to one decimal (0.3/day = about 2 a week). */
    static double perDay(long sold, long trackedSeconds) {
        return Math.round(sold * 86_400.0 / trackedSeconds * 10) / 10.0;
    }

    private final SnapshotRepository snapshotRepository;
    private final PriceExportRepository exportRepository;
    private final Clock clock;

    public PriceExportService(SnapshotRepository snapshotRepository,
                              PriceExportRepository exportRepository,
                              Clock clock) {
        this.snapshotRepository = snapshotRepository;
        this.exportRepository = exportRepository;
        this.clock = clock;
    }

    /**
     * {@code @Cacheable}: the first call for a house runs this method and saves the
     * answer in Redis under "priceExport::{houseId}". Later calls for that house get
     * the saved answer straight from Redis without running this code, until
     * SnapshotService.save() evicts it when that house gets new prices.
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.PRICE_EXPORT, key = "#auctionHouseId")
    public PriceExportResponse exportLatest(int auctionHouseId) {
        Snapshot latest = snapshotRepository.findTopByAuctionHouseIdOrderByLastModifiedDesc(auctionHouseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No prices stored for auction house " + auctionHouseId));

        Instant since = Instant.now(clock).minus(Duration.ofDays(7));
        long trackedSeconds = exportRepository.salesSecondsTracked(auctionHouseId, since);
        boolean salesKnown = trackedSeconds >= MIN_SALES_TRACKED.toSeconds();

        List<ExportedPrice> items = exportRepository.findSnapshotWithAverages(auctionHouseId, latest.getId(), since).stream()
                .map(r -> new ExportedPrice(r.itemId(), r.market(), r.min(), r.qty(),
                        r.points() >= MIN_DATA_POINTS ? r.avgMarket() : null,
                        salesKnown ? perDay(r.sold(), trackedSeconds) : null))
                .toList();

        return new PriceExportResponse(auctionHouseId, latest.getLastModified(), items.size(), items);
    }
}
