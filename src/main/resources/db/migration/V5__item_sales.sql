-- Estimated sales: auctions that vanished early between two snapshots (see SalesTracker).

-- How many seconds of trading this snapshot's sales numbers cover (time since the
-- previous snapshot). 0 = no estimate for this snapshot (e.g. first one after a restart).
ALTER TABLE snapshot ADD COLUMN sales_window_seconds INTEGER NOT NULL DEFAULT 0;

-- Separate table, not a column on item_price: an item can sell out completely,
-- and then it has sales but no listing (so no item_price row) in this snapshot.
CREATE TABLE item_sales (
    snapshot_id   BIGINT NOT NULL REFERENCES snapshot (id) ON DELETE CASCADE,
    item_id       BIGINT NOT NULL,
    sold_quantity BIGINT NOT NULL,
    PRIMARY KEY (snapshot_id, item_id)
);
