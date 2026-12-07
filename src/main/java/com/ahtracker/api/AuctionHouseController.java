package com.ahtracker.api;

import com.ahtracker.house.AuctionHouseService;
import com.ahtracker.house.AuctionHouseSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** GET /houses: which auction houses have prices, so a client knows which ?house= to ask for. */
@RestController
public class AuctionHouseController {

    private final AuctionHouseService auctionHouseService;

    public AuctionHouseController(AuctionHouseService auctionHouseService) {
        this.auctionHouseService = auctionHouseService;
    }

    @GetMapping("/houses")
    public List<AuctionHouseSummary> houses() {
        return auctionHouseService.listTracked();
    }
}
