package com.ahtracker.battlenet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Response body of POST https://oauth.battle.net/token */
public record TokenResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("token_type") String tokenType,
        @JsonProperty("expires_in") long expiresInSeconds
) {
    /** Records auto-generate toString() with every field. Mask the token so it never hits a log. */
    @Override
    public String toString() {
        return "TokenResponse[accessToken=***, tokenType=%s, expiresIn=%ds]"
                .formatted(tokenType, expiresInSeconds);
    }
}
