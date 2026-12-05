package com.ahtracker.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Typed binding for the {@code battlenet.*} block in application.yml.
 * {@code @Validated} makes the app refuse to start if a secret is missing,
 * instead of failing later with a confusing 401.
 */
@Validated
@ConfigurationProperties(prefix = "battlenet")
public record BattleNetProperties(
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String oauthUrl,
        @NotBlank String apiBaseUrl,
        @NotBlank String namespace,
        @NotBlank String staticNamespace,
        @NotBlank String locale
) {
    /** Keep the secret out of logs if this object is ever printed. */
    @Override
    public String toString() {
        return "BattleNetProperties[clientId=%s, clientSecret=***, apiBaseUrl=%s, namespace=%s]"
                .formatted(clientId, apiBaseUrl, namespace);
    }
}
