package com.ahtracker.snapshot;

import com.ahtracker.battlenet.BattleNetApiClient;
import com.ahtracker.battlenet.CommoditySnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * The "alarm clock": every poll-interval, ask Blizzard for new data and store it.
 *
 * fixedDelay (not fixedRate) means "wait X after the previous run FINISHES", so
 * a slow run can never overlap the next one.
 */
@Component
public class SnapshotIngestJob {

    private static final Logger log = LoggerFactory.getLogger(SnapshotIngestJob.class);

    private final BattleNetApiClient apiClient;
    private final SnapshotService snapshotService;

    public SnapshotIngestJob(BattleNetApiClient apiClient, SnapshotService snapshotService) {
        this.apiClient = apiClient;
        this.snapshotService = snapshotService;
    }

    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${ahtracker.poll-interval}")
    public void ingest() {
        try {
            Instant latest = snapshotService.latestLastModified().orElse(null);
            long start = System.nanoTime();
            Optional<CommoditySnapshot> fetched = apiClient.fetchCommodities(latest);

            if (fetched.isEmpty()) {
                log.info("No new commodities data since {}", latest);
                return;
            }
            snapshotService.save(fetched.get());
            log.info("Ingest finished in {} ms", (System.nanoTime() - start) / 1_000_000);
        } catch (Exception e) {
            // One bad run (Blizzard down, DB hiccup) must not kill the job.
            // Log it with the stack trace; the next run tries again.
            log.error("Commodities ingest failed, will retry next run", e);
        }
    }
}
