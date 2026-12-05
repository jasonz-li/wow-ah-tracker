-- "Market price" = the price of the cheapest 10% of units for sale.
--
-- Why: buyers always buy the cheapest listings first, so expensive listings can
-- sit unsold for days. The median of everything listed counts that stale stock;
-- the cheapest 10% is closer to what the item actually sells for, and unlike the
-- plain minimum it isn't fooled by one tiny listing at a silly-low price.
ALTER TABLE item_price ADD COLUMN market_price BIGINT;

-- Rows saved before this column existed: the minimum is our best guess.
UPDATE item_price SET market_price = min_price;

ALTER TABLE item_price ALTER COLUMN market_price SET NOT NULL;
