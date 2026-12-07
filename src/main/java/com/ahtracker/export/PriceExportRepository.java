package com.ahtracker.export;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class PriceExportRepository {

    /** Row straight from SQL, before the service decides whether usual7d is trustworthy. */
    record Row(long itemId, long market, long min, long qty, Long avgMarket, int points) {}

    private final JdbcTemplate jdbc;

    public PriceExportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Every item in one snapshot, each with its average market price (in the same
     * auction house) since {@code since}.
     *
     * One query instead of thousands: the inner SELECT works out the 7-day average for
     * ALL of the house's items at once (GROUP BY item_id), then LEFT JOIN attaches it to each row.
     * LEFT (not plain) JOIN so a brand-new item with no history still appears.
     */
    List<Row> findSnapshotWithAverages(int auctionHouseId, long snapshotId, Instant since) {
        return jdbc.query("""
                SELECT p.item_id, p.market_price, p.min_price, p.total_quantity,
                       b.avg_market, COALESCE(b.points, 0) AS points
                FROM item_price p
                LEFT JOIN (
                    SELECT h.item_id, round(avg(h.market_price)) AS avg_market, count(*) AS points
                    FROM item_price h
                    JOIN snapshot s ON s.id = h.snapshot_id
                    WHERE s.auction_house_id = ? AND s.last_modified >= ?
                    GROUP BY h.item_id
                ) b ON b.item_id = p.item_id
                WHERE p.snapshot_id = ?
                ORDER BY p.item_id
                """,
                (rs, rowNum) -> new Row(
                        rs.getLong("item_id"),
                        rs.getLong("market_price"),
                        rs.getLong("min_price"),
                        rs.getLong("total_quantity"),
                        rs.getObject("avg_market") == null ? null : rs.getLong("avg_market"),
                        rs.getInt("points")),
                auctionHouseId, Timestamp.from(since), snapshotId);
    }
}
