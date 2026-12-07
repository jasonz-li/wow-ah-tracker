package com.ahtracker.config;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * The {@code ahtracker.*} block in application.yml: what to track and how often.
 *
 * @param rulesetId     WoW: Forever ruleset (1 = PvP, 2 = Normal, 3 = Roleplay, 15 = Roleplay PvP)
 * @param auctionHouses ids of the auction houses to collect prices from
 * @param retention     how long to keep price history before the nightly cleanup deletes it
 */
@Validated
@ConfigurationProperties(prefix = "ahtracker")
public record AhTrackerProperties(
        @NotNull Duration pollInterval,
        @Positive int rulesetId,
        @NotEmpty List<Integer> auctionHouses,
        @NotNull Duration retention
) {}
