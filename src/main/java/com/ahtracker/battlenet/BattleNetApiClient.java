package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.AuctionHouseResponse;
import com.ahtracker.battlenet.dto.CommoditiesResponse;
import com.ahtracker.battlenet.dto.ItemResponse;
import com.ahtracker.config.BattleNetProperties;
import com.ahtracker.snapshot.Listing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Thin wrapper around the Battle.net Game Data API for WoW: Forever.
 * Callers get domain objects back and never deal with tokens, headers or URLs.
 *
 * WoW: Forever has no realms. Players are grouped into rulesets (PvP, Normal,
 * Roleplay, ...), and each ruleset has an Alliance, a Horde and a Blackwater
 * (neutral: Booty Bay, Gadgetzan, Everlook) auction house, each with its own prices.
 */
@Component
public class BattleNetApiClient {

    private static final Logger log = LoggerFactory.getLogger(BattleNetApiClient.class);

    private final RestClient restClient;
    private final BattleNetTokenProvider tokenProvider;
    private final BattleNetProperties props;

    public BattleNetApiClient(RestClient battleNetRestClient,
                              BattleNetTokenProvider tokenProvider,
                              BattleNetProperties props) {
        this.restClient = battleNetRestClient;
        this.tokenProvider = tokenProvider;
        this.props = props;
    }

    /**
     * Everything for sale in one auction house: commodities and gear.
     * Blizzard regenerates both lists together, roughly once an hour.
     *
     * Step 1 asks for the commodities with If-Modified-Since ("only send it if it
     * changed after this time"). If nothing changed we get an empty 304 and stop.
     * Step 2 (only when there IS new data) downloads the gear listings too.
     *
     * @param ifModifiedSince Last-Modified of the newest snapshot we have for this
     *                        house, or null if we have none
     * @return the snapshot, or empty if nothing changed (HTTP 304)
     */
    public Optional<HouseSnapshot> fetchHouse(int rulesetId, int houseId, Instant ifModifiedSince) {
        return withTokenRetry(() -> doFetchHouse(rulesetId, houseId, ifModifiedSince));
    }

    /**
     * GET /data/wow/item/{id}: name, quality and vendor price of one item.
     * Item data never changes during a patch, so it lives in the "static" namespace.
     *
     * @return the item, or empty if Blizzard doesn't know this id (HTTP 404)
     */
    public Optional<ItemResponse> fetchItem(long itemId) {
        try {
            return Optional.ofNullable(withTokenRetry(() -> restClient.get()
                    .uri(props.apiBaseUrl() + "/data/wow/item/{id}?locale={locale}", itemId, props.locale())
                    .headers(h -> h.setBearerAuth(tokenProvider.getAccessToken()))
                    .header("Battlenet-Namespace", props.staticNamespace())
                    .retrieve()
                    .body(ItemResponse.class)));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /**
     * Runs a call; if Battle.net says 401 (token revoked or expired early), gets a
     * fresh token and retries exactly once. A second 401 propagates instead of looping.
     * Shared by every endpoint so the retry rule lives in one place.
     */
    private <T> T withTokenRetry(Supplier<T> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("Battle.net returned 401, refreshing token and retrying once");
            tokenProvider.invalidate();
            return call.get();
        }
    }

    private Optional<HouseSnapshot> doFetchHouse(int rulesetId, int houseId, Instant ifModifiedSince) {
        // 1. Commodities, conditional: usually answered with a cheap 304
        ResponseEntity<CommoditiesResponse> commodities = restClient.get()
                .uri(props.apiBaseUrl() + "/data/wow/ruleset/{ruleset}/auctions/{house}/commodities?locale={locale}",
                        rulesetId, houseId, props.locale())
                .headers(h -> {
                    // The token goes in the Authorization header, never in the URL
                    // (Blizzard requires this, and it keeps the token out of access logs).
                    h.setBearerAuth(tokenProvider.getAccessToken());
                    if (ifModifiedSince != null) {
                        h.setIfModifiedSince(ifModifiedSince);
                    }
                })
                .header("Battlenet-Namespace", props.namespace())
                .retrieve()
                .toEntity(CommoditiesResponse.class);

        if (commodities.getStatusCode() == HttpStatus.NOT_MODIFIED) {
            return Optional.empty(); // nothing new: Blizzard sent no body
        }

        // 2. Gear and other one-off items: part of the auction house's own response
        AuctionHouseResponse house = restClient.get()
                .uri(props.apiBaseUrl() + "/data/wow/ruleset/{ruleset}/auctions/{house}?locale={locale}",
                        rulesetId, houseId, props.locale())
                .headers(h -> h.setBearerAuth(tokenProvider.getAccessToken()))
                .header("Battlenet-Namespace", props.namespace())
                .retrieve()
                .body(AuctionHouseResponse.class);

        List<Listing> listings = new ArrayList<>();
        CommoditiesResponse commodityBody = commodities.getBody();
        if (commodityBody != null && commodityBody.auctions() != null) {
            for (CommoditiesResponse.CommodityAuction a : commodityBody.auctions()) {
                listings.add(new Listing(a.id(), a.item().id(), a.quantity(), a.unitPrice(),
                        Listing.atLeastTwoHours(a.timeLeft())));
            }
        }
        if (house != null && house.auctions() != null) {
            for (AuctionHouseResponse.ItemAuction a : house.auctions()) {
                if (a.buyout() != null && a.quantity() > 0) { // skip bid-only auctions
                    listings.add(new Listing(a.id(), a.item().id(), a.quantity(), a.buyout() / a.quantity(),
                            Listing.atLeastTwoHours(a.timeLeft())));
                }
            }
        }

        long lastModifiedMillis = commodities.getHeaders().getLastModified(); // -1 if absent
        Instant lastModified = lastModifiedMillis > 0 ? Instant.ofEpochMilli(lastModifiedMillis) : null;
        String name = house != null && house.name() != null ? house.name() : "Auction house " + houseId;

        return Optional.of(new HouseSnapshot(houseId, name, lastModified, listings));
    }
}
