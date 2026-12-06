package com.ahtracker.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ahtracker.export.PriceExportResponse;
import com.ahtracker.export.PriceExportService;

/**
 * GET /prices/export: every commodity's latest price in one response, for the
 * addon updater. The service is injected through the constructor.
 */
@RestController
public class PriceExportController {
    private final PriceExportService priceExportService;

    public PriceExportController(PriceExportService priceExportService){
        this.priceExportService = priceExportService;
    }

    @GetMapping("/prices/export")
    public PriceExportResponse export(){
        return priceExportService.exportLatest();
    }
}
