package com.ahtracker;

import com.ahtracker.battlenet.BattleNetApiClient;
import com.ahtracker.battlenet.CommoditySnapshot;
import com.ahtracker.battlenet.dto.CommoditiesResponse.CommodityAuction;
import com.ahtracker.battlenet.dto.CommoditiesResponse.ItemRef;
import com.ahtracker.config.CacheConfig;
import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Shared setup for integration tests: the WHOLE app, started for real, talking to
 * a real Postgres and a real Redis that Testcontainers runs in throwaway Docker
 * containers.
 *
 * Why not an in-memory database like H2? Because then we'd be testing a different
 * database. Our SQL (Flyway migrations, the GROUP BY export query, batch inserts)
 * must work on Postgres, so we test on Postgres.
 *
 * The containers are started once (static block) and shared by every test class.
 * Testcontainers removes them automatically when the test run ends.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class IntegrationTestBase {

    /** @ServiceConnection: Spring points the datasource at this container automatically. */
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    /** Fake Blizzard: tests must never depend on a real external API. */
    @MockitoBean
    protected BattleNetApiClient battleNetApiClient;

    @LocalServerPort
    int port;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    CacheManager cacheManager;

    private static final AtomicLong auctionIds = new AtomicLong();

    /** Every test starts from an empty database and an empty cache. */
    @BeforeEach
    void resetState() {
        RestAssured.port = port;
        jdbc.update("DELETE FROM snapshot"); // item_price rows go with it (ON DELETE CASCADE)
        jdbc.update("DELETE FROM item");
        cacheManager.getCache(CacheConfig.PRICE_EXPORT).clear();
    }

    protected static CommoditySnapshot snapshot(Instant lastModified, CommodityAuction... auctions) {
        return new CommoditySnapshot(lastModified, Arrays.asList(auctions));
    }

    protected static CommodityAuction listing(long itemId, long quantity, long unitPrice) {
        return new CommodityAuction(auctionIds.incrementAndGet(), new ItemRef(itemId), quantity, unitPrice, "LONG");
    }
}
