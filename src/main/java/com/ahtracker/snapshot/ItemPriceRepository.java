package com.ahtracker.snapshot;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Writes item_price rows with plain JDBC instead of JPA.
 *
 * Why: we insert ~9,400 rows every snapshot. JPA would track every row as an
 * entity object, and with our composite key it would even run a SELECT before
 * each INSERT. A JDBC batch sends them in big chunks, which is far faster.
 * (The ?reWriteBatchedInserts=true flag in DB_URL lets the Postgres driver merge
 * each chunk into one multi-row INSERT.)
 */
@Repository
public class ItemPriceRepository {

    private static final int BATCH_SIZE = 1000;

    private final JdbcTemplate jdbc;

    public ItemPriceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertAll(long snapshotId, List<ItemPriceStats> stats) {
        jdbc.batchUpdate("""
                INSERT INTO item_price (snapshot_id, item_id, min_price, avg_price, median_price, total_quantity)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                stats,
                BATCH_SIZE,
                (ps, s) -> {
                    ps.setLong(1, snapshotId);
                    ps.setLong(2, s.itemId());
                    ps.setLong(3, s.minPrice());
                    ps.setLong(4, s.avgPrice());
                    ps.setLong(5, s.medianPrice());
                    ps.setLong(6, s.totalQuantity());
                });
    }
}
