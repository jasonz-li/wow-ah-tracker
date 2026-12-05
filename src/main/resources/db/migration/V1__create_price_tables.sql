-- One row per commodities snapshot we stored (roughly one per hour).
CREATE TABLE snapshot (
    id            BIGSERIAL   PRIMARY KEY,
    -- When Blizzard generated the data (HTTP Last-Modified). UNIQUE is the
    -- database-level guarantee that the same snapshot is never stored twice.
    last_modified TIMESTAMPTZ NOT NULL UNIQUE,
    fetched_at    TIMESTAMPTZ NOT NULL,
    listing_count INTEGER     NOT NULL,
    item_count    INTEGER     NOT NULL
);

-- One row per item per snapshot: the summary, not the ~160k raw listings.
-- All prices are in copper (1 gold = 10,000 copper).
CREATE TABLE item_price (
    snapshot_id    BIGINT NOT NULL REFERENCES snapshot (id) ON DELETE CASCADE,
    item_id        BIGINT NOT NULL,
    min_price      BIGINT NOT NULL,
    avg_price      BIGINT NOT NULL,
    median_price   BIGINT NOT NULL,
    total_quantity BIGINT NOT NULL,
    PRIMARY KEY (snapshot_id, item_id)
);

-- Makes "price history for item X" fast: Postgres can jump straight to item X's
-- rows instead of scanning the whole table.
CREATE INDEX idx_item_price_item_snapshot ON item_price (item_id, snapshot_id);
