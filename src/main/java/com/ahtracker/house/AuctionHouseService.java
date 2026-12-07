package com.ahtracker.house;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuctionHouseService {

    private final JdbcTemplate jdbc;

    public AuctionHouseService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Every auction house we have prices for, with its newest snapshot.
     * LATERAL = "for each house, run this little sub-query": here, pick that
     * house's newest snapshot.
     */
    public List<AuctionHouseSummary> listTracked() {
        return jdbc.query("""
                SELECT h.id, h.name, s.last_modified, s.item_count
                FROM auction_house h
                JOIN LATERAL (
                    SELECT last_modified, item_count
                    FROM snapshot
                    WHERE auction_house_id = h.id
                    ORDER BY last_modified DESC
                    LIMIT 1
                ) s ON true
                ORDER BY h.id
                """,
                (rs, rowNum) -> new AuctionHouseSummary(
                        rs.getInt("id"),
                        rs.getString("name"),
                        rs.getTimestamp("last_modified").toInstant(),
                        rs.getInt("item_count")));
    }
}
