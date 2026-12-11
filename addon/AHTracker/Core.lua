-- AH Tracker: fresh WoW: Forever auction house prices in item tooltips.
--
-- The prices live in AHTrackerData (Data.lua). WoW addons can't use the
-- internet, so a small desktop updater downloads that file from the AH Tracker
-- server. New prices show up after /reload or the next login.
--
-- Data.lua format (prices in copper):
--   AHTrackerData.houses[houseId] = { name = "Horde Auction House", snapshot = <unix time>,
--                                     items = { [itemId] = { market, min, quantity, usual7d, soldPerDay, tier } } }
--   usual7d = 0 means "not enough history yet"; soldPerDay = -1 (or missing) means
--   the server hasn't watched long enough to know how fast it sells.
--   tier = how well it sells compared with every item on that auction house:
--   4 Hot Seller (top 10%), 3 Sells Well, 2 Sells Slowly, 1 Rarely Sells (bottom 30%), 0 unknown.

local ADDON_NAME = ...
local floor, format = math.floor, string.format

local FACTION_CUT = 0.05            -- Alliance / Horde auction houses keep 5% of every sale
local NEUTRAL_CUT = 0.15            -- Booty Bay (Blackwater) keeps 15%
local NEUTRAL_EXTRA = 1.10          -- only send you to Booty Bay if it pays 10%+ more after the cut
local STALE_SECONDS = 3 * 60 * 60   -- older than this: show the age in orange

local GOLD, GRAY, ORANGE = "|cffffd100", "|cff9d9d9d", "|cffff9933"
local GREEN, RED, WHITE, RESET = "|cff33ff33", "|cffff4040", "|cffffffff", "|r"

local TIERS = {
  [1] = { ORANGE, "Rarely Sells" },
  [2] = { GRAY, "Sells Slowly" },
  [3] = { WHITE, "Sells Well" },
  [4] = { GREEN, "Hot Seller" },
}
local SELLS_ENOUGH = 2              -- "Sells Slowly" or better is worth listing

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

-- "Horde Auction House" -> "Horde AH". The neutral Blackwater house is the one in
-- Booty Bay (and Gadgetzan, Everlook), so call it what players call it.
local function shortName(name)
  name = name or "?"
  if name:find("Blackwater", 1, true) then return "Booty Bay AH" end
  return (name:gsub(" Auction House", " AH"))
end

-- 16903 -> "16,903"
local function commas(n)
  local s = tostring(floor(n)):reverse():gsub("(%d%d%d)", "%1,"):reverse()
  return (s:gsub("^,", ""))
end

local function tierOf(row)
  local t = row and row[6]
  if not t or t < 1 or not row[5] or row[5] < 0 then return nil end   -- not known yet
  return t
end

-- "Hot Seller, about 16,903/day": the tier (vs. the whole market) and the rough speed.
-- "about", not "~": WoW's tooltip font draws the tilde oddly.
local function salesText(row)
  local tier, perDay = tierOf(row), row[5]
  if not tier then return GRAY .. "Sales: still learning" .. RESET end
  local color, name = TIERS[tier][1], TIERS[tier][2]
  local speed
  if perDay >= 1 then speed = "about " .. commas(perDay + 0.5) .. "/day"
  elseif perDay > 0 then speed = "about " .. math.max(1, floor(perDay * 7 + 0.5)) .. "/week"
  else speed = "none seen" end
  return color .. name .. RESET .. ", " .. speed
end

-- Where to sell: your faction's house or Booty Bay, whichever pays more after its
-- cut, among the ones where the item actually sells. Booty Bay only wins by 10%+,
-- because it's a trip and fewer people buy there.
-- Returns the winning house's label and what one item pays after the cut.
local function bestHouse(mineRow, neutralRow)
  local best, bestNet
  if mineRow and (tierOf(mineRow) or 0) >= SELLS_ENOUGH then
    best, bestNet = "Sell on AH", floor(mineRow[1] * (1 - FACTION_CUT))
  end
  if neutralRow and (tierOf(neutralRow) or 0) >= SELLS_ENOUGH then
    local net = floor(neutralRow[1] * (1 - NEUTRAL_CUT))
    if not bestNet or net >= bestNet * NEUTRAL_EXTRA then
      best, bestNet = "Sell at Booty Bay", net
    end
  end
  return best, bestNet
end

-- The one-word answer: where to sell, or vendor it
local function verdict(mineRow, neutralRow, vendor)
  local best, bestNet = bestHouse(mineRow, neutralRow)
  if best then
    if vendor and vendor >= bestNet then return RED .. "Sell to Vendor" .. RESET end
    return GREEN .. best .. RESET
  end
  if not tierOf(mineRow) and not tierOf(neutralRow) then   -- no sales data yet: price only
    local row = mineRow or neutralRow
    local cut = mineRow and FACTION_CUT or NEUTRAL_CUT
    if vendor and vendor >= floor(row[1] * (1 - cut)) then return RED .. "Sell to Vendor" .. RESET end
    return GRAY .. "Sell on AH?" .. RESET
  end
  if vendor and vendor > 0 then return RED .. "Sell to Vendor" .. RESET end   -- nobody buys it on the AH
  return ORANGE .. "Slow Seller" .. RESET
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

  -- Each house: its price, then how well it sells THERE (a high price means
  -- nothing if nobody buys)
  for _, h in ipairs({ { mine, mineRow }, { neutral, neutralRow } }) do
    local house, row = h[1], h[2]
    if row then
      tooltip:AddDoubleLine("  " .. shortName(house.name), money(row[1]), 1, 1, 1, 1, 1, 1)
      tooltip:AddDoubleLine("    " .. salesText(row), commas(row[3]) .. " listed",
                            0.8, 0.8, 0.8, 0.8, 0.8, 0.8)
    end
  end

  -- The answer: which house pays most after its cut (5% / 15%) and sells, or the vendor
  local sell = vendorPrice(itemID)
  local left = (sell and sell > 0) and ("  Vendor " .. money(sell)) or "  Best"
  tooltip:AddDoubleLine(left, verdict(mineRow, neutralRow, sell), 1, 1, 1, 1, 1, 1)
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

-- Reload button ---------------------------------------------------------------
-- WoW only reads Data.lua at login or /reload. The updater downloads new prices
-- every 30 minutes, so once the loaded file is an hour old there's almost
-- certainly a newer one waiting: show a tiny "AH" button that reloads on click.
-- Hidden in combat. Drag to move. "/aht button" turns it off (and back on).

local RELOAD_AFTER = 60 * 60
local CHECK_EVERY = 30   -- seconds between age checks
local reloadButton

-- AHTrackerSettings is saved by WoW between sessions (## SavedVariables in the .toc)
local function settings()
  if type(AHTrackerSettings) ~= "table" then AHTrackerSettings = {} end
  if AHTrackerSettings.showReloadButton == nil then AHTrackerSettings.showReloadButton = true end
  return AHTrackerSettings
end

local function dataAge()
  if type(AHTrackerData) ~= "table" then return nil end   -- no data loaded at all
  return time() - (AHTrackerData.generatedAt or 0)
end

local function inCombat()
  return InCombatLockdown and InCombatLockdown()
end

local function updateReloadButton()
  if not reloadButton then return end
  local loadedAge = dataAge()
  local old = not loadedAge or loadedAge >= RELOAD_AFTER
  if settings().showReloadButton and old and not inCombat() then
    reloadButton:Show()
  else
    reloadButton:Hide()
  end
end

local function createReloadButton()
  local b = CreateFrame("Button", "AHTrackerReloadButton", UIParent)
  b:SetSize(20, 12)
  b:SetFrameStrata("HIGH")
  b:SetClampedToScreen(true)

  local pos = settings().buttonPos
  if pos then
    b:SetPoint(pos[1], UIParent, pos[2], pos[3], pos[4])
  else
    b:SetPoint("TOP", UIParent, "TOP", 0, -2)
  end

  local bg = b:CreateTexture(nil, "BACKGROUND")
  bg:SetAllPoints()
  if bg.SetColorTexture then bg:SetColorTexture(0, 0, 0, 0.6) end

  local label = b:CreateFontString(nil, "OVERLAY", "GameFontNormalSmall")
  label:SetPoint("CENTER")
  label:SetText(ORANGE .. "AH" .. RESET)

  -- Drag to move; the spot is remembered
  b:SetMovable(true)
  b:RegisterForDrag("LeftButton")
  b:SetScript("OnDragStart", function(self) self:StartMoving() end)
  b:SetScript("OnDragStop", function(self)
    self:StopMovingOrSizing()
    local point, _, relativePoint, x, y = self:GetPoint()
    settings().buttonPos = { point, relativePoint, x, y }
  end)

  b:SetScript("OnClick", function()
    if not inCombat() then ReloadUI() end
  end)
  b:SetScript("OnEnter", function(self)
    GameTooltip:SetOwner(self, "ANCHOR_BOTTOM")
    GameTooltip:AddLine("AH Tracker")
    GameTooltip:AddLine(format("Prices loaded %s ago. Newer ones are downloaded.", age(dataAge() or 0)), 1, 1, 1)
    GameTooltip:AddLine("Click: reload to get them. Drag: move.", 0.8, 0.8, 0.8)
    GameTooltip:AddLine("/aht button: hide this button.", 0.8, 0.8, 0.8)
    GameTooltip:Show()
  end)
  b:SetScript("OnLeave", function() GameTooltip:Hide() end)

  b:Hide()
  return b
end

-- /aht: what data is loaded and how old it is. /aht button: show/hide the reload button.
SLASH_AHTRACKER1 = "/aht"
SlashCmdList["AHTRACKER"] = function(msg)
  msg = (msg or ""):lower():match("^%s*(.-)%s*$")
  if msg == "button" then
    settings().showReloadButton = not settings().showReloadButton
    print(GOLD .. "AH Tracker:" .. RESET .. " reload button " ..
          (settings().showReloadButton and "on (shows when prices are 1h+ old)" or "off"))
    updateReloadButton()
    return
  end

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
  print("  /aht button: " .. (settings().showReloadButton and "hide" or "show") .. " the reload button")
end

-- Events: a line at login (saved settings are ready by then), and the reload
-- button follows combat. A small timer re-checks the data's age.
local eventFrame = CreateFrame("Frame")
eventFrame:RegisterEvent("PLAYER_LOGIN")
eventFrame:RegisterEvent("PLAYER_REGEN_DISABLED")   -- entering combat
eventFrame:RegisterEvent("PLAYER_REGEN_ENABLED")    -- leaving combat
eventFrame:SetScript("OnEvent", function(_, event)
  if event == "PLAYER_LOGIN" then
    if type(AHTrackerData) == "table" then
      print(format("%sAH Tracker:%s prices from %s ago (/aht for details)", GOLD, RESET,
                   age(time() - (AHTrackerData.generatedAt or 0))))
    else
      print(GOLD .. "AH Tracker:" .. RESET .. " no prices yet. Run the updater, then /reload.")
    end
    reloadButton = reloadButton or createReloadButton()
  end
  updateReloadButton()
end)

local sinceCheck = 0
eventFrame:SetScript("OnUpdate", function(_, elapsed)
  sinceCheck = sinceCheck + elapsed
  if sinceCheck >= CHECK_EVERY then
    sinceCheck = 0
    updateReloadButton()
  end
end)
