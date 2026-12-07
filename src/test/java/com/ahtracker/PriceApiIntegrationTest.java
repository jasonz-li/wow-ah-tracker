package com.ahtracker;

import com.ahtracker.item.Item;
import com.ahtracker.item.ItemRepository;
import com.ahtracker.snapshot.SnapshotService;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

/**
 * RestAssured API tests: real HTTP requests to the running app, which reads from
 * the real Postgres container. This checks everything together: controller,
 * service, SQL, JSON format and error responses.
 *
 * Test data, Wool Cloth (2592): 100 @ 500c, 50 @ 600c, 10 @ 900c (160 units)
 *   min = 500, market (cheapest 10% of units) = 500
 */
class PriceApiIntegrationTest extends IntegrationTestBase {

    private static final long WOOL_CLOTH = 2592;
    private static final long SILK_CLOTH = 4306;

    @Autowired SnapshotService snapshotService;
    @Autowired ItemRepository itemRepository;

    private final Instant oneHourAgo = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

    private void storeTestSnapshot() {
        itemRepository.save(new Item(WOOL_CLOTH, "Wool Cloth", "COMMON", 33, Instant.now()));
        snapshotService.save(snapshot(oneHourAgo,
                listing(WOOL_CLOTH, 100, 500),
                listing(WOOL_CLOTH, 50, 600),
                listing(WOOL_CLOTH, 10, 900),
                listing(SILK_CLOTH, 5, 1_500)));
    }

    @Test
    void healthCheckIsUp() {
        when().get("/actuator/health")
                .then().statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    void exportIs404BeforeAnyPricesAreStored() {
        when().get("/prices/export")
                .then().statusCode(404);
    }

    @Test
    void exportReturnsEveryItemFromTheLatestSnapshot() {
        storeTestSnapshot();

        when().get("/prices/export")
                .then().statusCode(200)
                .contentType(ContentType.JSON)
                .body("snapshotTime", equalTo(oneHourAgo.toString()))
                .body("itemCount", equalTo(2))
                .body("items.find { it.id == 2592 }.market", equalTo(500))
                .body("items.find { it.id == 2592 }.min", equalTo(500))
                .body("items.find { it.id == 2592 }.qty", equalTo(160))
                // only one snapshot so far: not enough history for a "usual" price
                .body("items.find { it.id == 2592 }.usual7d", nullValue());
    }

    @Test
    void currentPriceIncludesNameSignalAndVendorComparison() {
        storeTestSnapshot();

        when().get("/items/{id}/current", WOOL_CLOTH)
                .then().statusCode(200)
                .body("name", equalTo("Wool Cloth"))
                .body("minPrice", equalTo(500))
                .body("marketPrice", equalTo(500))
                .body("totalQuantity", equalTo(160))
                .body("vs7Days.signal", equalTo("NOT_ENOUGH_DATA"))
                // 500c on the AH (475c after the 5% cut) beats 33c at a vendor
                .body("vendor.bestPlaceToSell", equalTo("AUCTION_HOUSE"));
    }

    @Test
    void historyReturnsOnePointPerSnapshotOldestFirst() {
        itemRepository.save(new Item(WOOL_CLOTH, "Wool Cloth", "COMMON", 33, Instant.now()));
        snapshotService.save(snapshot(oneHourAgo.minus(1, ChronoUnit.HOURS), listing(WOOL_CLOTH, 20, 700)));
        snapshotService.save(snapshot(oneHourAgo, listing(WOOL_CLOTH, 20, 650)));

        given().queryParam("days", 1)
                .when().get("/items/{id}/history", WOOL_CLOTH)
                .then().statusCode(200)
                .body("points", hasSize(2))
                .body("points[0].minPrice", equalTo(700))
                .body("points[1].minPrice", equalTo(650));
    }

    @Test
    void searchFindsItemsByPartOfTheirName() {
        storeTestSnapshot();

        given().queryParam("name", "wool")
                .when().get("/items/search")
                .then().statusCode(200)
                .body("", hasSize(1))
                .body("[0].id", equalTo((int) WOOL_CLOTH));
    }

    @Test
    void unknownItemGives404ProblemDetail() {
        when().get("/items/{id}/current", 999_999)
                .then().statusCode(404)
                .contentType("application/problem+json")
                .body("status", equalTo(404));
    }

    @Test
    void invalidInputGives400() {
        storeTestSnapshot();

        given().queryParam("days", 0)
                .when().get("/items/{id}/history", WOOL_CLOTH)
                .then().statusCode(400);

        given().queryParam("name", "w")
                .when().get("/items/search")
                .then().statusCode(400);
    }
}
