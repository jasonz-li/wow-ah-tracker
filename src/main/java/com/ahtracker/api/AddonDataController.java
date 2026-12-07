package com.ahtracker.api;

import com.ahtracker.addon.AddonDataService;
import com.ahtracker.config.AhTrackerProperties;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * GET /prices/addon-data.lua?houses=110,113,116: the addon's data file, as Lua.
 * Without ?houses= it includes every tracked auction house.
 */
@RestController
public class AddonDataController {

    private final AddonDataService addonDataService;
    private final AhTrackerProperties props;

    public AddonDataController(AddonDataService addonDataService, AhTrackerProperties props) {
        this.addonDataService = addonDataService;
        this.props = props;
    }

    @GetMapping(value = "/prices/addon-data.lua", produces = MediaType.TEXT_PLAIN_VALUE)
    public String addonData(@RequestParam(required = false) @Size(max = 20) List<Integer> houses) {
        return addonDataService.buildLua(houses == null || houses.isEmpty() ? props.auctionHouses() : houses);
    }
}
