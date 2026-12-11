package com.ahtracker.export;

/**
 * One item in the export. Short field names on purpose: this list has ~7,000
 * entries per house, and the addon updater downloads it often. All prices in copper.
 *
 * @param id         Blizzard item id (the addon looks prices up by this)
 * @param market     market price (cheapest 10% of units): the number to show in the tooltip
 * @param min        cheapest single listing
 * @param qty        units for sale
 * @param usual7d    average market price over the last 7 days, or null if there isn't
 *                   enough history yet
 * @param soldPerDay estimated units sold per day over the last 7 days (see SalesTracker),
 *                   or null if we haven't watched this house long enough to say
 * @param demandTier how well it sells compared with the whole auction house:
 *                   4 hot (top 10%), 3 well, 2 slowly, 1 rarely (bottom 30%); null if unknown
 */
public record ExportedPrice(long id, long market, long min, long qty, Long usual7d, Double soldPerDay,
                            Integer demandTier) {

    /** Without a sales estimate (tests, and houses we haven't watched long enough). */
    public ExportedPrice(long id, long market, long min, long qty, Long usual7d) {
        this(id, market, min, qty, usual7d, null, null);
    }
}
