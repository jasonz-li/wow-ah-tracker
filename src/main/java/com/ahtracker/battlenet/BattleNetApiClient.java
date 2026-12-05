package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.CommoditiesResponse;
import com.ahtracker.battlenet.dto.ItemResponse;
import com.ahtracker.config.BattleNetProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Thin wrapper around the Battle.net Game Data API.
 * Callers get domain objects back and never deal with tokens, headers or URLs.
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
     * GET /data/wow/auctions/commodities: every region-wide commodity listing
     * (herbs, ore, cloth, ...). Blizzard regenerates it roughly once an hour.
     *
     * @param ifModifiedSince Last-Modified of the newest snapshot we already have,
     *                        or null if we have none. Sent as If-Modified-Since:
     *                        "only send the data if it changed after this time".
     * @return the snapshot, or empty if Blizzard says nothing changed (HTTP 304)
     */
    public Optional<CommoditySnapshot> fetchCommodities(Instant ifModifiedSince) {
        return withTokenRetry(() -> doFetchCommodities(ifModifiedSince));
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

    private Optional<CommoditySnapshot> doFetchCommodities(Instant ifModifiedSince) {
        ResponseEntity<CommoditiesResponse> response = restClient.get()
                .uri(props.apiBaseUrl() + "/data/wow/auctions/commodities?locale={locale}", props.locale())
                .headers(h -> {
                    // Blizzard no longer accepts ?access_token= in the URL: the token goes
                    // in the Authorization header (also keeps it out of access logs).
                    h.setBearerAuth(tokenProvider.getAccessToken());
                    if (ifModifiedSince != null) {
                        h.setIfModifiedSince(ifModifiedSince);
                    }
                })
                .header("Battlenet-Namespace", props.namespace())
                .retrieve()
                .toEntity(CommoditiesResponse.class);

        if (response.getStatusCode() == HttpStatus.NOT_MODIFIED) {
            return Optional.empty(); // nothing new: Blizzard sent no body, we downloaded ~nothing
        }

        CommoditiesResponse body = response.getBody();
        List<CommoditiesResponse.CommodityAuction> auctions =
                (body == null || body.auctions() == null) ? List.of() : body.auctions();

        long lastModifiedMillis = response.getHeaders().getLastModified(); // -1 if absent
        Instant lastModified = lastModifiedMillis > 0 ? Instant.ofEpochMilli(lastModifiedMillis) : null;

        return Optional.of(new CommoditySnapshot(lastModified, auctions));
    }
}
