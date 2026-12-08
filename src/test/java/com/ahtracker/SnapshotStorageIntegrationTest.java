package com.ahtracker;

import com.ahtracker.snapshot.SnapshotIngestJob;
import com.ahtracker.snapshot.SnapshotRetentionJob;
import com.ahtracker.snapshot.SnapshotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Storage and caching against the real Postgres and Redis containers: things a
 * unit test with mocks can't prove (the UNIQUE constraint, the transaction, the
 * cache really landing in and leaving Redis).
 */
class SnapshotStorageIntegrationTest extends IntegrationTestBase {

    private static final long WOOL_CLOTH = 2592;

    @Autowired SnapshotService snapshotService;
    @Autowired SnapshotIngestJob ingestJob;
    @Autowired SnapshotRetentionJob retentionJob;
    @Autowired StringRedisTemplate redis;

    private final Instant lastModified = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void ingestJobStoresEveryConfiguredHouse() {
        // application.yml tracks houses 110, 113 and 116; 116 has nothing new (304)
        when(battleNetApiClient.fetchHouse(anyInt(), eq(ALLIANCE_AH), any()))
                .thenReturn(Optional.of(snapshot(ALLIANCE_AH, lastModified, listing(WOOL_CLOTH, 10, 800))));
        when(battleNetApiClient.fetchHouse(anyInt(), eq(HORDE_AH), any()))
                .thenReturn(Optional.of(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 500), listing(WOOL_CLOTH, 5, 400))));

        ingestJob.ingest();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM snapshot", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT p.min_price FROM item_price p JOIN snapshot s ON s.id = p.snapshot_id
                WHERE s.auction_house_id = ? AND p.item_id = ?""", Long.class, HORDE_AH, WOOL_CLOTH)).isEqualTo(400);
    }

    @Test
    void oneFailingHouseDoesNotStopTheOthers() {
        when(battleNetApiClient.fetchHouse(anyInt(), eq(ALLIANCE_AH), any()))
                .thenThrow(new RuntimeException("Blizzard hiccup"));
        when(battleNetApiClient.fetchHouse(anyInt(), eq(HORDE_AH), any()))
                .thenReturn(Optional.of(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 500))));

        ingestJob.ingest();

        assertThat(jdbc.queryForObject("SELECT auction_house_id FROM snapshot", Integer.class)).isEqualTo(HORDE_AH);
    }

    @Test
    void sameSnapshotIsOnlyStoredOncePerHouse() {
        boolean first = snapshotService.save(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 500)));
        boolean again = snapshotService.save(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 500)));
        // Same time, different house: that's a different snapshot and must be kept
        boolean otherHouse = snapshotService.save(snapshot(ALLIANCE_AH, lastModified, listing(WOOL_CLOTH, 10, 800)));

        assertThat(first).isTrue();
        assertThat(again).isFalse();
        assertThat(otherHouse).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM snapshot", Integer.class)).isEqualTo(2);
    }

    @Test
    void retentionJobDeletesOnlyOldHistory() {
        Instant fortyDaysAgo = Instant.now().minus(40, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        snapshotService.save(snapshot(HORDE_AH, fortyDaysAgo, listing(WOOL_CLOTH, 10, 500)));
        snapshotService.save(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 450)));

        int deleted = retentionJob.deleteOldSnapshots(); // retention is 35 days

        assertThat(deleted).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM snapshot", Integer.class)).isEqualTo(1);
        // the old snapshot's item_price rows went with it (ON DELETE CASCADE)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM item_price", Integer.class)).isEqualTo(1);
    }

    @Test
    void exportEstimatesSalesPerDayOnceTheHouseWasWatchedLongEnough() {
        long slowItem = 9999;
        Instant start = Instant.now().minus(14, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        for (int hour = 0; hour < 14; hour++) {
            snapshotService.save(snapshot(HORDE_AH, start.plus(hour, ChronoUnit.HOURS),
                    auction(1000 + hour, WOOL_CLOTH, 2, 500, true),   // bought out every hour: 2 sold
                    auction(5000 + hour, WOOL_CLOTH, 3, 600, false),  // about to expire: never counted
                    auction(7, slowItem, 1, 90_000, true)));           // sits there unsold all day
        }

        // 13 hourly comparisons (the first snapshot has nothing before it), 2 sold each
        assertThat(jdbc.queryForObject("SELECT sum(sold_quantity) FROM item_sales", Long.class)).isEqualTo(26);

        given().queryParam("house", HORDE_AH).get("/prices/export").then().statusCode(200)
                .body("items.find { it.id == 2592 }.soldPerDay", equalTo(48.0f))   // 26 in 13h = 48/day
                .body("items.find { it.id == 9999 }.soldPerDay", equalTo(0.0f));
    }

    @Test
    void noSalesEstimateBeforeTwelveHoursOfWatching() {
        snapshotService.save(snapshot(HORDE_AH, lastModified.minus(1, ChronoUnit.HOURS), auction(1, WOOL_CLOTH, 2, 500, true)));
        snapshotService.save(snapshot(HORDE_AH, lastModified, auction(2, WOOL_CLOTH, 2, 500, true)));

        given().queryParam("house", HORDE_AH).get("/prices/export").then().statusCode(200)
                .body("items[0].soldPerDay", org.hamcrest.Matchers.nullValue());
    }

    @Test
    void exportIsCachedPerHouseAndClearedWhenThatHouseGetsNewPrices() {
        snapshotService.save(snapshot(HORDE_AH, lastModified, listing(WOOL_CLOTH, 10, 500)));
        snapshotService.save(snapshot(ALLIANCE_AH, lastModified, listing(WOOL_CLOTH, 10, 800)));
        assertThat(redis.keys("priceExport::*")).isEmpty();

        // 1st request per house: built from Postgres, then saved in Redis
        given().queryParam("house", HORDE_AH).get("/prices/export").then().statusCode(200);
        given().queryParam("house", ALLIANCE_AH).get("/prices/export").then().statusCode(200);
        assertThat(redis.keys("priceExport::*")).containsExactlyInAnyOrder("priceExport::110", "priceExport::113");

        // New Horde prices: only the Horde export is stale and thrown away
        snapshotService.save(snapshot(HORDE_AH, lastModified.plus(1, ChronoUnit.HOURS), listing(WOOL_CLOTH, 10, 450)));
        assertThat(redis.keys("priceExport::*")).containsExactly("priceExport::110");

        // Next Horde request shows the new price, not the old cached one
        given().queryParam("house", HORDE_AH).get("/prices/export").then().statusCode(200)
                .body("items[0].market", equalTo(450));
    }
}
