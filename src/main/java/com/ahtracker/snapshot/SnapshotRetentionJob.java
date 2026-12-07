package com.ahtracker.snapshot;

import com.ahtracker.config.AhTrackerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * The "cleaner": once a night, delete price history older than the retention
 * period, so the database never outgrows its disk.
 */
@Component
public class SnapshotRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(SnapshotRetentionJob.class);

    private final SnapshotRepository snapshotRepository;
    private final AhTrackerProperties props;
    private final Clock clock;

    public SnapshotRetentionJob(SnapshotRepository snapshotRepository, AhTrackerProperties props, Clock clock) {
        this.snapshotRepository = snapshotRepository;
        this.props = props;
        this.clock = clock;
    }

    /** Cron "sec min hour day month weekday": every day at 04:30 UTC, a quiet time. */
    @Scheduled(cron = "0 30 4 * * *", zone = "UTC")
    @Transactional
    public int deleteOldSnapshots() {
        Instant cutoff = Instant.now(clock).minus(props.retention());
        int deleted = snapshotRepository.deleteOlderThan(cutoff);
        log.info("Retention: deleted {} snapshots older than {}", deleted, cutoff);
        return deleted;
    }
}
