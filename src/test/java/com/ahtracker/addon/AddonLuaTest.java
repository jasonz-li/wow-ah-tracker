package com.ahtracker.addon;

import com.ahtracker.export.ExportedPrice;
import com.ahtracker.export.PriceExportResponse;
import com.ahtracker.export.PriceExportService;
import com.ahtracker.house.AuctionHouse;
import com.ahtracker.house.AuctionHouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.jse.JsePlatform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs the real addon code (addon/AHTracker/Core.lua) and the generated data
 * file in a Lua engine (LuaJ), with a fake WoW API. Nobody has to log in to the
 * game to know the tooltip works.
 */
class AddonLuaTest {

    private static final Instant SNAPSHOT = Instant.parse("2026-12-07T22:00:00Z");
    private static final Instant NOW = SNAPSHOT.plusSeconds(25 * 60);   // prices are 25 min old

    /** Fake WoW API: just enough for Core.lua. Tooltip lines are collected in `lines`. */
    private static final String FAKE_WOW_API = """
            lines = {}
            local function tooltip()
              return {
                AddDoubleLine = function(self, left, right) table.insert(lines, left .. " | " .. right) end,
                Show = function(self) end,
                IsForbidden = function(self) return false end,
              }
            end
            GameTooltip, ItemRefTooltip = tooltip(), tooltip()
            Enum = { TooltipDataType = { Item = 0 } }
            TooltipDataProcessor = { AddTooltipPostCall = function(kind, fn) itemTooltipHook = fn end }
            playerFaction = "Horde"
            UnitFactionGroup = function(unit) return playerFaction end
            time = function() return %d end
            -- Every item vendors for 10c, except 3005 (can't be sold to a vendor)
            C_Item = { GetItemInfo = function(id) return "Item", nil, nil, nil, nil, nil, nil, nil, nil, nil,
                                                         id == 3005 and 0 or 10 end }
            SlashCmdList = {}
            printed = {}
            print = function(text) table.insert(printed, text) end
            -- Frames: remember shown/hidden and scripts; every other method does nothing
            frames = {}
            CreateFrame = function(kind, name)
              local f = { shown = true, scripts = {} }
              setmetatable(f, { __index = function() return function() end end })
              f.Show = function(self) self.shown = true end
              f.Hide = function(self) self.shown = false end
              f.SetScript = function(self, script, fn) self.scripts[script] = fn end
              f.CreateFontString = function() return CreateFrame() end
              f.CreateTexture = function() return CreateFrame() end
              table.insert(frames, f)
              if name then _G[name] = f end
              return f
            end
            UIParent = CreateFrame()
            inCombat = false
            InCombatLockdown = function() return inCombat end
            -- Helpers for the test: fire an event / let 30 seconds pass
            fire = function(event) for _, f in ipairs(frames) do if f.scripts.OnEvent then f.scripts.OnEvent(f, event) end end end
            tick = function() for _, f in ipairs(frames) do if f.scripts.OnUpdate then f.scripts.OnUpdate(f, 31) end end end
            """.formatted(NOW.getEpochSecond());

    private Globals lua;
    private AddonDataService service;

    @BeforeEach
    void setUp() {
        PriceExportService exports = mock(PriceExportService.class);
        // Tiers: 4 Hot Seller, 3 Sells Well, 2 Sells Slowly, 1 Rarely Sells
        when(exports.exportLatest(113)).thenReturn(new PriceExportResponse(113, SNAPSHOT, 8, List.of(
                new ExportedPrice(2447, 132, 130, 7601, 150L, 310.0, 4),   // Peacebloom: sells a lot
                new ExportedPrice(2592, 250, 240, 900, null, null, null),  // Wool Cloth: no history at all yet
                new ExportedPrice(3000, 5000, 5000, 2, null, 0.2, 1),      // gear: ~1 sale a week
                new ExportedPrice(3001, 4000, 4000, 1, null, 0.0, 1),      // nobody buys it
                new ExportedPrice(3002, 8, 8, 40, null, 50.0, 3),          // AH price (8c) under vendor (10c)
                new ExportedPrice(3003, 100, 100, 30, null, 40.0, 3),      // pays far more at Booty Bay
                new ExportedPrice(3004, 100, 100, 30, null, 40.0, 3),      // pricier at Booty Bay, but nobody buys there
                new ExportedPrice(3005, 900, 900, 1, null, 0.1, 1))));     // can't vendor it, rarely sells
        when(exports.exportLatest(116)).thenReturn(new PriceExportResponse(116, SNAPSHOT, 3, List.of(
                new ExportedPrice(2447, 140, 130, 50, 120L, 1200.0, 4),    // after 15%: 119c, less than Horde's 125c
                new ExportedPrice(3003, 200, 200, 5, null, 12.0, 3),       // after 15%: 170c vs Horde's 95c
                new ExportedPrice(3004, 300, 300, 5, null, 0.0, 1))));
        when(exports.exportLatest(110)).thenReturn(new PriceExportResponse(110, SNAPSHOT, 1, List.of(
                new ExportedPrice(2447, 200, 190, 3000, 0L))));

        AuctionHouseRepository houses = mock(AuctionHouseRepository.class);
        when(houses.findById(110)).thenReturn(Optional.of(new AuctionHouse(110, "Alliance Auction House")));
        when(houses.findById(113)).thenReturn(Optional.of(new AuctionHouse(113, "Horde Auction House")));
        when(houses.findById(116)).thenReturn(Optional.of(new AuctionHouse(116, "Blackwater Auction House")));

        service = new AddonDataService(exports, houses, Clock.fixed(NOW, ZoneOffset.UTC));
        lua = JsePlatform.standardGlobals();
    }

    private void loadAddon() throws IOException {
        lua.load(FAKE_WOW_API, "fake-wow-api").call();
        lua.load(service.buildLua(List.of(110, 113, 116)), "Data.lua").call();
        String core = Files.readString(Path.of("addon", "AHTracker", "Core.lua"));
        lua.load(core, "Core.lua").call(LuaValue.valueOf("AHTracker"));   // WoW passes the addon name as "..."
    }

    private List<String> hoverItem(long itemId) {
        lua.load("lines = {}").call();
        LuaTable data = new LuaTable();
        data.set("id", itemId);
        lua.get("itemTooltipHook").call(lua.get("GameTooltip"), data);
        List<String> result = new ArrayList<>();
        LuaTable lines = lua.get("lines").checktable();
        for (int i = 1; i <= lines.length(); i++) {
            result.add(lines.get(i).tojstring());
        }
        return result;
    }

    @Test
    void generatedDataFileIsValidLua() {
        lua.load(service.buildLua(List.of(113)), "Data.lua").call();

        LuaValue peacebloom = lua.get("AHTrackerData").get("houses").get(113).get("items").get(2447);
        assertThat(peacebloom.get(1).toint()).isEqualTo(132);    // market
        assertThat(peacebloom.get(4).toint()).isEqualTo(150);    // usual 7-day
        assertThat(lua.get("AHTrackerData").get("houses").get(113).get("name").tojstring())
                .isEqualTo("Horde Auction House");
    }

    @Test
    void tooltipShowsBothHousesWithHowWellItSellsThereAndWhereToSell() throws IOException {
        loadAddon();

        assertThat(hoverItem(2447)).containsExactly(
                "|cffffd100AH Tracker|r | |cff9d9d9d25m ago|r",
                "  Horde AH | 1s 32c",
                "    |cff33ff33Hot Seller|r, about 310/day | 7,601 listed",
                "  Booty Bay AH | 1s 40c",
                "    |cff33ff33Hot Seller|r, about 1,200/day | 50 listed",
                "  Vendor 10c | |cff33ff33Sell on AH|r");   // Horde pays 125c after 5%, Booty Bay 119c after 15%
    }

    @Test
    void bootyBayWinsOnlyWhenItPaysMoreAfterItsCutAndTheItemSellsThere() throws IOException {
        loadAddon();

        assertThat(hoverItem(3003)).contains("  Vendor 10c | |cff33ff33Sell at Booty Bay|r");
        // 300c at Booty Bay looks better, but nobody buys it there
        assertThat(hoverItem(3004)).contains(
                "    |cffff9933Rarely Sells|r, none seen | 5 listed",
                "  Vendor 10c | |cff33ff33Sell on AH|r");
    }

    @Test
    void noSalesVerdictUntilThereIsHistory() throws IOException {
        loadAddon();

        assertThat(hoverItem(2592)).contains(
                "  Horde AH | 2s 50c",
                "    |cff9d9d9dSales: still learning|r | 900 listed",
                "  Vendor 10c | |cff9d9d9dSell on AH?|r");
    }

    @Test
    void itemsThatRarelySellGoToTheVendorEvenWhenTheAhPriceIsHigher() throws IOException {
        loadAddon();

        assertThat(hoverItem(3000)).contains(
                "    |cffff9933Rarely Sells|r, about 1/week | 2 listed",
                "  Vendor 10c | |cffff4040Sell to Vendor|r");
        assertThat(hoverItem(3001)).contains("    |cffff9933Rarely Sells|r, none seen | 1 listed");
        // Can't be vendored: just a warning
        assertThat(hoverItem(3005)).contains("  Best | |cffff9933Slow Seller|r");
    }

    @Test
    void vendorWinsWhenItPaysMore() throws IOException {
        loadAddon();

        assertThat(hoverItem(3002)).contains("  Vendor 10c | |cffff4040Sell to Vendor|r");
    }

    @Test
    void allianceCharactersSeeTheAllianceHouse() throws IOException {
        loadAddon();
        lua.load("playerFaction = 'Alliance'").call();

        assertThat(hoverItem(2447)).anyMatch(line -> line.startsWith("  Alliance AH | 2s 0c"))
                                   .noneMatch(line -> line.startsWith("  Horde AH"));
    }

    @Test
    void itemsNotOnTheAuctionHouseGetNoExtraLines() throws IOException {
        loadAddon();

        assertThat(hoverItem(999_999)).isEmpty();
    }

    private boolean reloadButtonShown() {
        return lua.get("AHTrackerReloadButton").get("shown").toboolean();
    }

    @Test
    void reloadButtonAppearsOnceTheLoadedPricesAreAnHourOld() throws IOException {
        loadAddon();
        lua.load("fire('PLAYER_LOGIN')").call();
        assertThat(reloadButtonShown()).isFalse();            // file was downloaded 0 min ago

        lua.load("time = function() return %d end; tick()".formatted(NOW.plusSeconds(3600).getEpochSecond())).call();
        assertThat(reloadButtonShown()).isTrue();

        lua.load("inCombat = true; fire('PLAYER_REGEN_DISABLED')").call();
        assertThat(reloadButtonShown()).isFalse();            // never in the way during a fight
        lua.load("inCombat = false; fire('PLAYER_REGEN_ENABLED')").call();
        assertThat(reloadButtonShown()).isTrue();
    }

    @Test
    void reloadButtonCanBeTurnedOffAndTheChoiceIsSaved() throws IOException {
        loadAddon();
        lua.load("fire('PLAYER_LOGIN'); time = function() return %d end; tick()"
                .formatted(NOW.plusSeconds(7200).getEpochSecond())).call();
        assertThat(reloadButtonShown()).isTrue();

        lua.get("SlashCmdList").get("AHTRACKER").call(LuaValue.valueOf("button"));

        assertThat(reloadButtonShown()).isFalse();
        assertThat(lua.get("AHTrackerSettings").get("showReloadButton").toboolean()).isFalse();
        lua.load("tick()").call();
        assertThat(reloadButtonShown()).isFalse();            // stays off

        lua.get("SlashCmdList").get("AHTRACKER").call(LuaValue.valueOf(" BUTTON "));
        assertThat(reloadButtonShown()).isTrue();
    }

    @Test
    void slashCommandReportsWhatIsLoaded() throws IOException {
        loadAddon();
        lua.get("SlashCmdList").get("AHTRACKER").call();

        LuaTable printed = lua.get("printed").checktable();
        List<String> out = new ArrayList<>();
        for (int i = 1; i <= printed.length(); i++) out.add(printed.get(i).tojstring());
        assertThat(out).anyMatch(l -> l.contains("Horde Auction House (113): 8 items, prices from 25m ago"));
        assertThat(out).anyMatch(l -> l.contains("Your faction's auction house: Horde Auction House"));
    }
}
