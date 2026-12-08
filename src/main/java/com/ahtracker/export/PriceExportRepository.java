package com.ahtracker.export;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class PriceExportRepository {

    /** Row straight from SQL, before the service decides whether usual7d is trustworthy. */
    record Row(long itemId, long market, long min, long qty, Long avgMarket, int points, long sold) {}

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
     * The second subquery does the same for estimated sales (units sold since {@code since}).
     */
    List<Row> findSnapshotWithAverages(int auctionHouseId, long snapshotId, Instant since) {
        Timestamp sinceTs = Timestamp.from(since);
        return jdbc.query("""
                SELECT p.item_id, p.market_price, p.min_price, p.total_quantity,
                       b.avg_market, COALESCE(b.points, 0) AS points, COALESCE(c.sold, 0) AS sold
                FROM item_price p
                LEFT JOIN (
                    SELECT h.item_id, round(avg(h.market_price)) AS avg_market, count(*) AS points
                    FROM item_price h
                    JOIN snapshot s ON s.id = h.snapshot_id
                    WHERE s.auction_house_id = ? AND s.last_modified >= ?
                    GROUP BY h.item_id
                ) b ON b.item_id = p.item_id
                LEFT JOIN (
                    SELECT x.item_id, sum(x.sold_quantity) AS sold
                    FROM item_sales x
                    JOIN snapshot s ON s.id = x.snapshot_id
                    WHERE s.auction_house_id = ? AND s.last_modified >= ?
                    GROUP BY x.item_id
                ) c ON c.item_id = p.item_id
                WHERE p.snapshot_id = ?
                ORDER BY p.item_id
                """,
                (rs, rowNum) -> new Row(
                        rs.getLong("item_id"),
                        rs.getLong("market_price"),
                        rs.getLong("min_price"),
                        rs.getLong("total_quantity"),
                        rs.getObject("avg_market") == null ? null : rs.getLong("avg_market"),
                        rs.getInt("points"),
                        rs.getLong("sold")),
                auctionHouseId, sinceTs, auctionHouseId, sinceTs, snapshotId);
    }

    /** How many seconds of trading the sales numbers since {@code since} cover, for one house. */
    long salesSecondsTracked(int auctionHouseId, Instant since) {
        Long seconds = jdbc.queryForObject("""
                SELECT COALESCE(sum(sales_window_seconds), 0)
                FROM snapshot
                WHERE auction_house_id = ? AND last_modified >= ?
                """, Long.class, auctionHouseId, Timestamp.from(since));
        return seconds == null ? 0 : seconds;
    }
}
