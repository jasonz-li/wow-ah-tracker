package com.ahtracker.api;

import com.ahtracker.api.dto.CurrentPriceResponse;
import com.ahtracker.api.dto.ItemSummary;
import com.ahtracker.api.dto.PriceHistoryResponse;
import com.ahtracker.item.ItemQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The "windows" people talk to the app through. Deliberately thin: read the
 * request, call the service, return the result. No business logic here, so the
 * logic can be tested without any HTTP.
 *
 * The @Min/@Max/@NotBlank annotations are checked by Spring before the method
 * runs; bad input gets an automatic 400 Bad Request.
 */
@RestController
@RequestMapping("/items")
public class ItemController {

    private final ItemQueryService itemQueryService;

    public ItemController(ItemQueryService itemQueryService) {
        this.itemQueryService = itemQueryService;
    }

    /** GET /items/search?name=cloth */
    @GetMapping("/search")
    public List<ItemSummary> search(@RequestParam @NotBlank @Size(min = 2, max = 50) String name) {
        return itemQueryService.search(name);
    }

    /** GET /items/2592/current?house=113 (prices differ per auction house, so the house is required) */
    @GetMapping("/{itemId}/current")
    public CurrentPriceResponse current(@PathVariable long itemId, @RequestParam int house) {
        return itemQueryService.current(itemId, house);
    }

    /** GET /items/2592/history?house=113&days=7 (1 to 90, default 7) */
    @GetMapping("/{itemId}/history")
    public PriceHistoryResponse history(@PathVariable long itemId,
                                        @RequestParam int house,
                                        @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return itemQueryService.history(itemId, house, days);
    }
}
