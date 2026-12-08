package com.ahtracker.snapshot;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads and writes item_price rows with plain SQL (JdbcTemplate) instead of JPA.
 *
 * Writes: we insert thousands of rows every snapshot. JPA would track every row as an
 * entity object, and with our composite key it would even run a SELECT before
 * each INSERT. A JDBC batch sends them in big chunks, which is far faster.
 * (The ?reWriteBatchedInserts=true flag in DB_URL lets the Postgres driver merge
 * each chunk into one multi-row INSERT.)
 *
 * Reads: the history queries join two tables and use averages, which is simplest
 * to write (and to read) as SQL.
 */
@Repository
public class ItemPriceRepository {

    private static final int BATCH_SIZE = 1000;

    private static final RowMapper<PricePoint> PRICE_POINT = (rs, rowNum) -> new PricePoint(
            rs.getTimestamp("last_modified").toInstant(),
            rs.getLong("min_price"),
            rs.getLong("market_price"),
            rs.getLong("median_price"),
            rs.getLong("total_quantity"));

    private final JdbcTemplate jdbc;

    public ItemPriceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertAll(long snapshotId, List<ItemPriceStats> stats) {
        jdbc.batchUpdate("""
                INSERT INTO item_price
                    (snapshot_id, item_id, min_price, market_price, avg_price, median_price, total_quantity)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                stats,
                BATCH_SIZE,
                (ps, s) -> {
                    ps.setLong(1, snapshotId);
                    ps.setLong(2, s.itemId());
                    ps.setLong(3, s.minPrice());
                    ps.setLong(4, s.marketPrice());
                    ps.setLong(5, s.avgPrice());
                    ps.setLong(6, s.medianPrice());
                    ps.setLong(7, s.totalQuantity());
                });
    }

    /** Estimated units sold per item since the previous snapshot (see SalesTracker). */
    public void insertSales(long snapshotId, Map<Long, Long> soldByItem) {
        jdbc.batchUpdate("INSERT INTO item_sales (snapshot_id, item_id, sold_quantity) VALUES (?, ?, ?)",
                List.copyOf(soldByItem.entrySet()),
                BATCH_SIZE,
                (ps, e) -> {
                    ps.setLong(1, snapshotId);
                    ps.setLong(2, e.getKey());
                    ps.setLong(3, e.getValue());
                });
    }

    /** The newest prices we have for an item in one auction house, or empty if it was never listed there. */
    public Optional<PricePoint> findLatest(int auctionHouseId, long itemId) {
        return jdbc.query("""
                SELECT s.last_modified, p.min_price, p.market_price, p.median_price, p.total_quantity
                FROM item_price p
                JOIN snapshot s ON s.id = p.snapshot_id
                WHERE s.auction_house_id = ? AND p.item_id = ?
                ORDER BY p.snapshot_id DESC
                LIMIT 1
                """, PRICE_POINT, auctionHouseId, itemId).stream().findFirst();
    }

    /** Every stored price for an item in one auction house since a moment in time, oldest first. */
    public List<PricePoint> findHistory(int auctionHouseId, long itemId, Instant since) {
        return jdbc.query("""
                SELECT s.last_modified, p.min_price, p.market_price, p.median_price, p.total_quantity
                FROM item_price p
                JOIN snapshot s ON s.id = p.snapshot_id
                WHERE s.auction_house_id = ? AND p.item_id = ? AND s.last_modified >= ?
                ORDER BY s.last_modified
                """, PRICE_POINT, auctionHouseId, itemId, Timestamp.from(since));
    }

    /** Average market price in one auction house since a moment in time, and how many snapshots it's based on. */
    public PriceBaseline findBaseline(int auctionHouseId, long itemId, Instant since) {
        return jdbc.queryForObject("""
                SELECT round(avg(p.market_price)) AS avg_price, count(*) AS points
                FROM item_price p
                JOIN snapshot s ON s.id = p.snapshot_id
                WHERE s.auction_house_id = ? AND p.item_id = ? AND s.last_modified >= ?
                """,
                (rs, rowNum) -> new PriceBaseline(
                        rs.getObject("avg_price") == null ? null : rs.getLong("avg_price"),
                        rs.getInt("points")),
                auctionHouseId, itemId, Timestamp.from(since));
    }
}
