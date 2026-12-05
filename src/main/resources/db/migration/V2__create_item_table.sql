-- Item names and details from Blizzard's Item API, so we can search by name
-- and compare auction prices against the vendor price.
CREATE TABLE item (
    id                BIGINT      PRIMARY KEY,   -- Blizzard's item id (same as item_price.item_id)
    name              TEXT        NOT NULL,
    quality           TEXT,                      -- COMMON, RARE, EPIC, ...
    vendor_sell_price BIGINT      NOT NULL,      -- copper an NPC vendor pays you for one
    fetched_at        TIMESTAMPTZ NOT NULL
);
