package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.CommoditiesResponse;
import com.ahtracker.config.BattleNetProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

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
     */
    public CommoditySnapshot fetchCommodities() {
        try {
            return doFetchCommodities();
        } catch (HttpClientErrorException.Unauthorized e) {
            // Token was revoked or expired early. Retry exactly once with a fresh one;
            // if that also fails, let the exception propagate instead of looping.
            log.warn("Battle.net returned 401, refreshing token and retrying once");
            tokenProvider.invalidate();
            return doFetchCommodities();
        }
    }

    private CommoditySnapshot doFetchCommodities() {
        ResponseEntity<CommoditiesResponse> response = restClient.get()
                .uri(props.apiBaseUrl() + "/data/wow/auctions/commodities?locale={locale}", props.locale())
                // Blizzard no longer accepts ?access_token= in the URL: the token goes
                // in the Authorization header (also keeps it out of access logs).
                .headers(h -> h.setBearerAuth(tokenProvider.getAccessToken()))
                .header("Battlenet-Namespace", props.namespace())
                .retrieve()
                .toEntity(CommoditiesResponse.class);

        CommoditiesResponse body = response.getBody();
        List<CommoditiesResponse.CommodityAuction> auctions =
                (body == null || body.auctions() == null) ? List.of() : body.auctions();

        long lastModifiedMillis = response.getHeaders().getLastModified(); // -1 if absent
        Instant lastModified = lastModifiedMillis > 0 ? Instant.ofEpochMilli(lastModifiedMillis) : null;

        return new CommoditySnapshot(lastModified, auctions);
    }
}
