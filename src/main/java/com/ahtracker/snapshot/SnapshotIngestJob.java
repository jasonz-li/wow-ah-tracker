package com.ahtracker.snapshot;

import com.ahtracker.battlenet.BattleNetApiClient;
import com.ahtracker.battlenet.HouseSnapshot;
import com.ahtracker.config.AhTrackerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * The "alarm clock": every poll-interval, ask Blizzard whether each tracked
 * auction house has new data, and store it.
 *
 * fixedDelay (not fixedRate) means "wait X after the previous run FINISHES", so
 * a slow run can never overlap the next one.
 */
@Component
public class SnapshotIngestJob {

    private static final Logger log = LoggerFactory.getLogger(SnapshotIngestJob.class);

    private final BattleNetApiClient apiClient;
    private final SnapshotService snapshotService;
    private final AhTrackerProperties props;

    public SnapshotIngestJob(BattleNetApiClient apiClient, SnapshotService snapshotService,
                             AhTrackerProperties props) {
        this.apiClient = apiClient;
        this.snapshotService = snapshotService;
        this.props = props;
    }

    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${ahtracker.poll-interval}")
    public void ingest() {
        for (int houseId : props.auctionHouses()) {
            ingestHouse(houseId);
        }
    }

    private void ingestHouse(int houseId) {
        try {
            Instant latest = snapshotService.latestLastModified(houseId).orElse(null);
            long start = System.nanoTime();
            Optional<HouseSnapshot> fetched = apiClient.fetchHouse(props.rulesetId(), houseId, latest);

            if (fetched.isEmpty()) {
                log.info("House {}: no new data since {}", houseId, latest);
                return;
            }
            snapshotService.save(fetched.get());
            log.info("House {}: ingest finished in {} ms", houseId, (System.nanoTime() - start) / 1_000_000);
        } catch (Exception e) {
            // One bad house (Blizzard hiccup, DB error) must not stop the others or
            // kill the job. Log it with the stack trace; the next run tries again.
            log.error("House {}: ingest failed, will retry next run", houseId, e);
        }
    }
}
