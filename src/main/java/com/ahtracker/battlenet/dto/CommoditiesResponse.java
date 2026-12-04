package com.ahtracker.battlenet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Only the fields we use. Spring Boot's ObjectMapper ignores unknown JSON
 * properties by default, so Blizzard adding fields won't break deserialization.
 */
public record CommoditiesResponse(List<CommodityAuction> auctions) {

    public record CommodityAuction(
            long id,
            ItemRef item,
            long quantity,
            /* Price per unit in copper (1 gold = 100 silver = 10,000 copper). long, never double. */
            @JsonProperty("unit_price") long unitPrice,
            @JsonProperty("time_left") String timeLeft
    ) {}

    public record ItemRef(long id) {}
}
