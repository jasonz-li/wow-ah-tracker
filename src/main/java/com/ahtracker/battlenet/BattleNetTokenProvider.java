package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.TokenResponse;
import com.ahtracker.config.BattleNetProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * OAuth 2.0 client-credentials flow against Battle.net.
 *
 * Tokens last ~24h, so we cache one in memory and only hit the OAuth server when
 * it is missing or about to expire. In-memory is fine because we run a single
 * instance; with several instances each would just hold its own token, which
 * Battle.net allows.
 */
@Component
public class BattleNetTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(BattleNetTokenProvider.class);

    /** Refresh this long before the real expiry, so a token never dies mid-request. */
    static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private final RestClient restClient;
    private final BattleNetProperties props;
    private final Clock clock;

    // Guarded by "this". Only touched inside synchronized methods.
    private String cachedToken;
    private Instant expiresAt;

    public BattleNetTokenProvider(RestClient battleNetRestClient, BattleNetProperties props, Clock clock) {
        this.restClient = battleNetRestClient;
        this.props = props;
        this.clock = clock;
    }

    /**
     * Returns a valid access token, fetching a new one if needed.
     * synchronized so two threads that both see an expired token don't both call
     * the OAuth server. Contention is negligible: we call this a few times an hour.
     */
    public synchronized String getAccessToken() {
        if (needsRefresh(Instant.now(clock))) {
            fetchNewToken();
        }
        return cachedToken;
    }

    /** Called when the API rejects our token (401), forcing a fresh fetch next time. */
    public synchronized void invalidate() {
        cachedToken = null;
        expiresAt = null;
    }

    // ------------------------------------------------------------------------
    // YOUR TURN: implement this method.
    //
    // Return true when we must fetch a new token:
    //   - we have no token yet (cachedToken or expiresAt is null), or
    //   - "now" is within REFRESH_MARGIN of expiresAt (or past it).
    //
    // Hint: java.time.Instant has isBefore/isAfter, and minus(Duration).
    //
    // Until you implement it, it returns true, so the app still works but asks
    // Battle.net for a new token on every single call.
    // ------------------------------------------------------------------------
    boolean needsRefresh(Instant now) {
        if (cachedToken == null || expiresAt == null || (now.isBefore(expiresAt) || now.isAfter(expiresAt.minus(5)))){
            return true;
        }
    }

    private void fetchNewToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");

        TokenResponse response = restClient.post()
                .uri(props.oauthUrl())
                // Client id/secret go in an HTTP Basic auth header, per the OAuth 2.0 spec
                .headers(h -> h.setBasicAuth(props.clientId(), props.clientSecret()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);

        if (response == null || response.accessToken() == null) {
            throw new IllegalStateException("Battle.net returned an empty token response");
        }

        cachedToken = response.accessToken();
        expiresAt = Instant.now(clock).plusSeconds(response.expiresInSeconds());
        log.info("Fetched new Battle.net access token, expires at {}", expiresAt);
    }
}
