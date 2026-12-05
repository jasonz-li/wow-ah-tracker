package com.ahtracker.battlenet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response of GET /data/wow/item/{id} (namespace static-us), only the fields we use.
 * With ?locale=en_US, "name" comes back as a plain string instead of every language.
 */
public record ItemResponse(
        long id,
        String name,
        Quality quality,
        @JsonProperty("sell_price") long sellPrice
) {
    public record Quality(String type) {}
}
