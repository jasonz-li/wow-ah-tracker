package com.ahtracker.battlenet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One WoW: Forever auction house, with its non-commodity listings (gear, pets,
 * recipes, ...) included in the same response. {@code auctions} is missing for
 * an empty house.
 */
public record AuctionHouseResponse(int id, String name, List<ItemAuction> auctions) {

    /**
     * Gear is always sold one per auction (quantity 1), so buyout = price of one item.
     * buyout is null for bid-only auctions: those have no fixed price, so we skip them.
     */
    public record ItemAuction(
            long id,
            CommoditiesResponse.ItemRef item,
            Long buyout,
            Long bid,
            long quantity,
            @JsonProperty("time_left") String timeLeft
    ) {}
}
