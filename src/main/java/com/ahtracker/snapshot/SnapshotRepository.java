package com.ahtracker.snapshot;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

/** Spring Data writes the SQL for these from the method names. */
public interface SnapshotRepository extends JpaRepository<Snapshot, Long> {

    boolean existsByAuctionHouseIdAndLastModified(int auctionHouseId, Instant lastModified);

    /** The newest snapshot of one auction house. */
    Optional<Snapshot> findTopByAuctionHouseIdOrderByLastModifiedDesc(int auctionHouseId);
}
