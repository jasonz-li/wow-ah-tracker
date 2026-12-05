package com.ahtracker.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ahtracker.export.PriceExportResponse;
import com.ahtracker.export.PriceExportService;

/**
 * YOUR TURN: build the endpoint GET /prices/export
 *
 * Look at ItemController next door: this one is the same idea, just smaller.
 *
 * 1. Give this class a field for the service that does the work:
 *        private final PriceExportService priceExportService;
 *    (import com.ahtracker.export.PriceExportService)
 *
 * 2. Add a constructor that takes a PriceExportService and stores it in the field.
 *    Spring sees the constructor and hands you the service automatically
 *    ("dependency injection"). You never write "new PriceExportService(...)".
 *
 * 3. Add a method that answers GET /prices/export:
 *      - annotate it with @GetMapping("/prices/export")
 *      - return type: PriceExportResponse (import com.ahtracker.export.PriceExportResponse)
 *      - body: one line, ask the service for the latest export and return it
 *    Spring turns the returned object into JSON for you.
 *
 * Check yourself:  .\mvnw.cmd test -Dtest=PriceExportControllerTest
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
