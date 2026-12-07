package com.ahtracker.snapshot;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/** Spring Data writes the SQL for these from the method names. */
public interface SnapshotRepository extends JpaRepository<Snapshot, Long> {

    boolean existsByAuctionHouseIdAndLastModified(int auctionHouseId, Instant lastModified);

    /** The newest snapshot of one auction house. */
    Optional<Snapshot> findTopByAuctionHouseIdOrderByLastModifiedDesc(int auctionHouseId);

    /**
     * One DELETE statement for all old snapshots. Their item_price rows are removed
     * by the database itself (ON DELETE CASCADE in migration V1).
     */
    @Modifying
    @Query("DELETE FROM Snapshot s WHERE s.lastModified < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
