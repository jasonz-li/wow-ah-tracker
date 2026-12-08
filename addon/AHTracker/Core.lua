-- AH Tracker: fresh WoW: Forever auction house prices in item tooltips.
--
-- The prices live in AHTrackerData (Data.lua). WoW addons can't use the
-- internet, so a small desktop updater downloads that file from the AH Tracker
-- server. New prices show up after /reload or the next login.
--
-- Data.lua format (prices in copper):
--   AHTrackerData.houses[houseId] = { name = "Horde Auction House", snapshot = <unix time>,
--                                     items = { [itemId] = { market, min, quantity, usual7d, soldPerDay } } }
--   usual7d = 0 means "not enough history yet"; soldPerDay = -1 (or missing) means
--   the server hasn't watched long enough to know how fast it sells.

local ADDON_NAME = ...
local floor, format = math.floor, string.format

local AH_CUT = 0.05                 -- faction auction houses keep 5% of every sale
local SIGNAL_PERCENT = 10           -- same threshold as the server's buy/sell signal
local STALE_SECONDS = 3 * 60 * 60   -- older than this: show the age in orange
local SLOW_PER_DAY = 1              -- sells less than once a day: don't promise an AH sale

local GOLD, GRAY, ORANGE = "|cffffd100", "|cff9d9d9d", "|cffff9933"
local GREEN, RED, RESET = "|cff33ff33", "|cffff4040", "|r"

local function money(copper)
  if C_CurrencyInfo and C_CurrencyInfo.GetCoinTextureString then
    return C_CurrencyInfo.GetCoinTextureString(copper)
  elseif GetCoinTextureString then
    return GetCoinTextureString(copper)
  end
  local g, s, c = floor(copper / 10000), floor(copper / 100) % 100, copper % 100
  if g > 0 then return format("%dg %ds %dc", g, s, c) end
  if s > 0 then return format("%ds %dc", s, c) end
  return format("%dc", c)
end

local function age(seconds)
  if seconds < 3600 then return format("%dm", floor(seconds / 60)) end
  if seconds < 86400 then return format("%dh", floor(seconds / 3600)) end
  return format("%dd", floor(seconds / 86400))
end

-- Today's price vs. the usual (7-day average), stock-market style:
-- green = above usual (good time to sell), red = below usual (good time to buy),
-- gray = within 10%.
local function trend(market, usual)
  if not usual or usual <= 0 then return "" end
  local pct = floor((market - usual) * 100 / usual + 0.5)
  local color = GRAY
  if pct >= SIGNAL_PERCENT then color = GREEN elseif pct <= -SIGNAL_PERCENT then color = RED end
  return format(" %s%s%d%%%s", color, pct > 0 and "+" or "", pct, RESET)
end

-- "Horde Auction House" -> "Horde AH". The neutral Blackwater house is the one in
-- Booty Bay (and Gadgetzan, Everlook), so call it what players call it.
local function shortName(name)
  name = name or "?"
  if name:find("Blackwater", 1, true) then return "Booty Bay AH" end
  return (name:gsub(" Auction House", " AH"))
end

-- How fast it sells, estimated by the server from auctions that vanished early
local function salesText(soldPerDay)
  if not soldPerDay or soldPerDay < 0 then return GRAY .. "Sales: still learning" .. RESET end
  if soldPerDay >= 1 then return format("Sells ~%d/day", floor(soldPerDay + 0.5)) end
  if soldPerDay > 0 then return format("Sells ~%d/week", math.max(1, floor(soldPerDay * 7 + 0.5))) end
  return ORANGE .. "No sales seen" .. RESET
end

-- AH vs. vendor, counting both what you'd get and whether it would actually sell
local function verdict(afterCut, vendor, soldPerDay)
  if vendor >= afterCut then return GOLD .. "Sell to Vendor" .. RESET end
  if not soldPerDay or soldPerDay < 0 then return GRAY .. "Sell on AH?" .. RESET end
  if soldPerDay < SLOW_PER_DAY then return ORANGE .. "Slow Seller" .. RESET end
  return GREEN .. "Sell on AH" .. RESET
end

-- Which houses matter to this character: its own faction's, plus the neutral
-- Blackwater one (Booty Bay, Gadgetzan, Everlook).
local function housesForPlayer()
  local data = AHTrackerData
  if type(data) ~= "table" or type(data.houses) ~= "table" then return nil, nil end
  local faction = UnitFactionGroup("player")
  local mine, neutral
  for _, house in pairs(data.houses) do
    local name = house.name or ""
    if faction and name:find(faction, 1, true) then
      mine = house
    elseif name:find("Blackwater", 1, true) then
      neutral = house
    end
  end
  return mine, neutral
end

local function vendorPrice(itemID)
  local getInfo = (C_Item and C_Item.GetItemInfo) or GetItemInfo
  if not getInfo then return nil end
  return (select(11, getInfo(itemID)))   -- 11th value = vendor sell price (nil if not cached yet)
end

local function addPrices(tooltip, itemID)
  if not itemID then return end
  local mine, neutral = housesForPlayer()
  local mineRow = mine and mine.items and mine.items[itemID]
  local neutralRow = neutral and neutral.items and neutral.items[itemID]
  if not mineRow and not neutralRow then return end

  local since = time() - ((mine or neutral).snapshot or 0)
  local ageText = since > STALE_SECONDS and (ORANGE .. age(since) .. " old" .. RESET)
                                         or (GRAY .. age(since) .. " ago" .. RESET)
  tooltip:AddDoubleLine(GOLD .. "AH Tracker" .. RESET, ageText)

  if mineRow then
    tooltip:AddDoubleLine("  " .. shortName(mine.name), money(mineRow[1]) .. trend(mineRow[1], mineRow[4]),
                          1, 1, 1, 1, 1, 1)
  end
  if neutralRow then
    tooltip:AddDoubleLine("  " .. shortName(neutral.name), money(neutralRow[1]) .. trend(neutralRow[1], neutralRow[4]),
                          1, 1, 1, 1, 1, 1)
  end

  -- Demand on your own auction house: a low price means nothing if nobody buys
  if mineRow then
    tooltip:AddDoubleLine("  " .. salesText(mineRow[5]), format("%d listed", mineRow[3]),
                          0.8, 0.8, 0.8, 0.8, 0.8, 0.8)
  end

  -- Vendor vs. auction house: what you'd really get after the 5% cut, and if it sells
  if mineRow then
    local sell = vendorPrice(itemID)
    if sell and sell > 0 then
      local afterCut = floor(mineRow[1] * (1 - AH_CUT))
      tooltip:AddDoubleLine("  Vendor " .. money(sell), verdict(afterCut, sell, mineRow[5]), 1, 1, 1, 1, 1, 1)
    end
  end
  tooltip:Show()   -- resize the tooltip to fit the new lines
end

local function onItemTooltip(tooltip, data)
  if tooltip ~= GameTooltip and tooltip ~= ItemRefTooltip then return end
  if tooltip.IsForbidden and tooltip:IsForbidden() then return end
  addPrices(tooltip, data and data.id)
end

if TooltipDataProcessor and TooltipDataProcessor.AddTooltipPostCall and Enum and Enum.TooltipDataType then
  -- Modern clients (WoW: Forever included): called after any item tooltip is built
  TooltipDataProcessor.AddTooltipPostCall(Enum.TooltipDataType.Item, onItemTooltip)
else
  -- Older clients
  local function legacy(tooltip)
    local _, link = tooltip:GetItem()
    addPrices(tooltip, link and tonumber(link:match("item:(%d+)")))
  end
  GameTooltip:HookScript("OnTooltipSetItem", legacy)
  ItemRefTooltip:HookScript("OnTooltipSetItem", legacy)
end

-- /aht: what data is loaded and how old it is
SLASH_AHTRACKER1 = "/aht"
SlashCmdList["AHTRACKER"] = function()
  local data = AHTrackerData
  if type(data) ~= "table" then
    print(GOLD .. "AH Tracker:" .. RESET .. " no prices yet. Run the updater, then /reload.")
    return
  end
  print(format("%sAH Tracker:%s file downloaded %s ago", GOLD, RESET, age(time() - (data.generatedAt or 0))))
  for id, house in pairs(data.houses or {}) do
    local count = 0
    for _ in pairs(house.items or {}) do count = count + 1 end
    print(format("  %s (%d): %d items, prices from %s ago", house.name or "?", id, count,
                 age(time() - (house.snapshot or 0))))
  end
  local mine = housesForPlayer()
  print("  Your faction's auction house: " .. (mine and mine.name or "not in the data"))
end

-- One line at login so you know the data is there (and how fresh)
local loginFrame = CreateFrame("Frame")
loginFrame:RegisterEvent("PLAYER_LOGIN")
loginFrame:SetScript("OnEvent", function()
  if type(AHTrackerData) == "table" then
    print(format("%sAH Tracker:%s prices from %s ago (/aht for details)", GOLD, RESET,
                 age(time() - (AHTrackerData.generatedAt or 0))))
  else
    print(GOLD .. "AH Tracker:" .. RESET .. " no prices yet. Run the updater, then /reload.")
  end
end)
