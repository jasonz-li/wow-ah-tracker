package com.ahtracker;

import com.ahtracker.snapshot.SnapshotIngestJob;
import com.ahtracker.snapshot.SnapshotService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static io.restassured.RestAssured.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;

/**
 * Storage and caching against the real Postgres and Redis containers: things a
 * unit test with mocks can't prove (the UNIQUE constraint, the transaction, the
 * cache really landing in and leaving Redis).
 */
class SnapshotStorageIntegrationTest extends IntegrationTestBase {

    private static final long WOOL_CLOTH = 2592;

    @Autowired SnapshotService snapshotService;
    @Autowired SnapshotIngestJob ingestJob;
    @Autowired StringRedisTemplate redis;

    private final Instant lastModified = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void ingestJobStoresWhatBlizzardReturns() {
        org.mockito.Mockito.when(battleNetApiClient.fetchCommodities(any()))
                .thenReturn(Optional.of(snapshot(lastModified, listing(WOOL_CLOTH, 10, 500), listing(WOOL_CLOTH, 5, 400))));

        ingestJob.ingest();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM snapshot", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT min_price FROM item_price WHERE item_id = ?", Long.class, WOOL_CLOTH)).isEqualTo(400);
    }

    @Test
    void sameSnapshotIsOnlyStoredOnce() {
        boolean first = snapshotService.save(snapshot(lastModified, listing(WOOL_CLOTH, 10, 500)));
        boolean second = snapshotService.save(snapshot(lastModified, listing(WOOL_CLOTH, 10, 500)));

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM snapshot", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM item_price", Integer.class)).isEqualTo(1);
    }

    @Test
    void exportIsCachedInRedisAndClearedWhenNewPricesArrive() {
        snapshotService.save(snapshot(lastModified, listing(WOOL_CLOTH, 10, 500)));
        assertThat(redis.keys("priceExport::*")).isEmpty();

        // 1st request: built from Postgres, then saved in Redis
        when().get("/prices/export").then().statusCode(200)
                .body("items[0].market", equalTo(500));
        assertThat(redis.keys("priceExport::*")).hasSize(1);

        // New snapshot: the cached export is now stale, so it must be thrown away
        snapshotService.save(snapshot(lastModified.plus(1, ChronoUnit.HOURS), listing(WOOL_CLOTH, 10, 450)));
        assertThat(redis.keys("priceExport::*")).isEmpty();

        // Next request shows the new price, not the old cached one
        when().get("/prices/export").then().statusCode(200)
                .body("items[0].market", equalTo(450));
    }
}
