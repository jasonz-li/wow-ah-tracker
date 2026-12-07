package com.ahtracker.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ahtracker.export.PriceExportResponse;
import com.ahtracker.export.PriceExportService;

/**
 * GET /prices/export?house=113: the latest price of every item in one auction
 * house, in one response, for the addon updater. The service is injected
 * through the constructor.
 */
@RestController
public class PriceExportController {
    private final PriceExportService priceExportService;

    public PriceExportController(PriceExportService priceExportService){
        this.priceExportService = priceExportService;
    }

    @GetMapping("/prices/export")
    public PriceExportResponse export(@RequestParam int house){
        return priceExportService.exportLatest(house);
    }
}
