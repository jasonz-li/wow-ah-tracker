-- Switch from the retail game to WoW: Forever.
--
-- Retail has ONE region-wide commodity market. WoW: Forever has no realms and no
-- single market: each ruleset has an Alliance, a Horde and a Blackwater (neutral,
-- Booty Bay) auction house, each with its own prices. So every snapshot now
-- belongs to one auction house.

CREATE TABLE auction_house (
    id   INTEGER PRIMARY KEY,   -- Blizzard's id, e.g. 113
    name TEXT    NOT NULL       -- e.g. "Horde Auction House"
);

-- Everything collected so far came from the retail game: a different economy and
-- a different item database. It would only mix wrong prices in, so remove it.
DELETE FROM snapshot;   -- item_price rows go with it (ON DELETE CASCADE)
DELETE FROM item;       -- refetched from WoW: Forever's own item data

ALTER TABLE snapshot
    ADD COLUMN auction_house_id INTEGER NOT NULL REFERENCES auction_house (id);

-- "Never store the same snapshot twice" is now per auction house: different
-- houses can (and do) share the same Last-Modified time. This constraint's index
-- also makes "latest snapshot of house X" fast.
ALTER TABLE snapshot DROP CONSTRAINT snapshot_last_modified_key;
ALTER TABLE snapshot
    ADD CONSTRAINT uq_snapshot_house_last_modified UNIQUE (auction_house_id, last_modified);
