package com.ahtracker.snapshot;

import com.ahtracker.battlenet.CommoditySnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private final ItemPriceRepository itemPriceRepository;
    private final SnapshotAggregator aggregator;
    private final Clock clock;

    public SnapshotService(SnapshotRepository snapshotRepository,
                           ItemPriceRepository itemPriceRepository,
                           SnapshotAggregator aggregator,
                           Clock clock) {
        this.snapshotRepository = snapshotRepository;
        this.itemPriceRepository = itemPriceRepository;
        this.aggregator = aggregator;
        this.clock = clock;
    }

    /** Last-Modified of the newest snapshot we have, used for the conditional GET. */
    @Transactional(readOnly = true)
    public Optional<Instant> latestLastModified() {
        return snapshotRepository.findTopByOrderByLastModifiedDesc().map(Snapshot::getLastModified);
    }

    /**
     * Aggregates and stores one snapshot.
     *
     * {@code @Transactional} = all or nothing: the snapshot row and its ~9,400
     * item_price rows are saved together, or (if anything fails halfway) none of
     * them are. We never end up with a half-saved hour of data.
     *
     * @return true if stored, false if we already had it
     */
    @Transactional
    public boolean save(CommoditySnapshot fetched) {
        Instant now = Instant.now(clock);
        Instant lastModified = fetched.lastModified() != null ? fetched.lastModified() : now;

        if (snapshotRepository.existsByLastModified(lastModified)) {
            log.info("Snapshot {} already stored, skipping", lastModified);
            return false;
        }

        List<ItemPriceStats> stats = aggregator.aggregate(fetched.auctions());

        Snapshot snapshot = snapshotRepository.save(
                new Snapshot(lastModified, now, fetched.auctions().size(), stats.size()));
        itemPriceRepository.insertAll(snapshot.getId(), stats);

        log.info("Stored snapshot {} (last modified {}): {} listings -> {} item rows",
                snapshot.getId(), lastModified, fetched.auctions().size(), stats.size());
        return true;
    }
}
