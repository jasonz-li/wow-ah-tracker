package com.ahtracker.snapshot;

import com.ahtracker.battlenet.HouseSnapshot;
import com.ahtracker.house.AuctionHouse;
import com.ahtracker.house.AuctionHouseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.ahtracker.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class SnapshotService {

    private static final Logger log = LoggerFactory.getLogger(SnapshotService.class);

    private final SnapshotRepository snapshotRepository;
    private final AuctionHouseRepository auctionHouseRepository;
    private final ItemPriceRepository itemPriceRepository;
    private final SnapshotAggregator aggregator;
    private final SalesTracker salesTracker;
    private final Clock clock;

    public SnapshotService(SnapshotRepository snapshotRepository,
                           AuctionHouseRepository auctionHouseRepository,
                           ItemPriceRepository itemPriceRepository,
                           SnapshotAggregator aggregator,
                           SalesTracker salesTracker,
                           Clock clock) {
        this.snapshotRepository = snapshotRepository;
        this.auctionHouseRepository = auctionHouseRepository;
        this.itemPriceRepository = itemPriceRepository;
        this.aggregator = aggregator;
        this.salesTracker = salesTracker;
        this.clock = clock;
    }

    /** Last-Modified of the newest snapshot we have for a house, used for the conditional GET. */
    @Transactional(readOnly = true)
    public Optional<Instant> latestLastModified(int auctionHouseId) {
        return snapshotRepository.findTopByAuctionHouseIdOrderByLastModifiedDesc(auctionHouseId)
                .map(Snapshot::getLastModified);
    }

    /**
     * Aggregates and stores one snapshot of one auction house.
     *
     * {@code @Transactional} = all or nothing: the snapshot row and its thousands of
     * item_price rows are saved together, or (if anything fails halfway) none of
     * them are. We never end up with a half-saved hour of data.
     *
     * {@code @CacheEvict}: new prices make this house's cached price export out of
     * date, so throw it away (only this house's: the key is the house id). The next export request rebuilds it from Postgres. (Because
     * the cache manager is transaction-aware, this happens after the commit.)
     * If the snapshot was a duplicate it evicts anyway: harmless, just one rebuild.
     *
     * @return true if stored, false if we already had it
     */
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.PRICE_EXPORT, key = "#fetched.houseId()")
    public boolean save(HouseSnapshot fetched) {
        Instant now = Instant.now(clock);
        Instant lastModified = fetched.lastModified() != null ? fetched.lastModified() : now;
        int houseId = fetched.houseId();

        if (snapshotRepository.existsByAuctionHouseIdAndLastModified(houseId, lastModified)) {
            log.info("House {} snapshot {} already stored, skipping", houseId, lastModified);
            return false;
        }

        // Insert the house the first time we see it (or refresh its name)
        auctionHouseRepository.save(new AuctionHouse(houseId, fetched.houseName()));

        List<ItemPriceStats> stats = aggregator.aggregate(fetched.listings());
        SalesTracker.SalesEstimate sales = salesTracker.record(houseId, lastModified, fetched.listings());

        Snapshot snapshot = snapshotRepository.save(new Snapshot(houseId, lastModified, now,
                fetched.listings().size(), stats.size(), (int) sales.window().toSeconds()));
        itemPriceRepository.insertAll(snapshot.getId(), stats);
        itemPriceRepository.insertSales(snapshot.getId(), sales.soldByItem());

        log.info("Stored snapshot {} for house {} (last modified {}): {} listings -> {} item rows, {} items sold",
                snapshot.getId(), houseId, lastModified, fetched.listings().size(), stats.size(),
                sales.soldByItem().size());
        return true;
    }
}
