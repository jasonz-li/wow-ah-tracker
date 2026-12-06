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
     * {@code @Cacheable}: the first call runs this method and saves the answer in
     * Redis under "priceExport". Later calls get the saved answer straight from
     * Redis without running this code, until SnapshotService.save() evicts it
     * when new prices arrive.
     */
    @Transactional(readOnly = true)
    @Cacheable(CacheConfig.PRICE_EXPORT)
    public PriceExportResponse exportLatest() {
        Snapshot latest = snapshotRepository.findTopByOrderByLastModifiedDesc()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No price snapshot stored yet"));

        Instant since = Instant.now(clock).minus(Duration.ofDays(7));
        List<ExportedPrice> items = exportRepository.findSnapshotWithAverages(latest.getId(), since).stream()
                .map(r -> new ExportedPrice(r.itemId(), r.market(), r.min(), r.qty(),
                        r.points() >= MIN_DATA_POINTS ? r.avgMarket() : null))
                .toList();

        return new PriceExportResponse(latest.getLastModified(), items.size(), items);
    }
}
