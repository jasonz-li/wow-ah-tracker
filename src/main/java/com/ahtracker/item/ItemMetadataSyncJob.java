package com.ahtracker.item;

import com.ahtracker.battlenet.BattleNetApiClient;
import com.ahtracker.battlenet.dto.ItemResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Fills in names/vendor prices for items we've seen in snapshots but not looked up yet.
 *
 * The first run has to look up ~9,400 items (one API call each), which takes a few
 * minutes. After that, only brand-new items are missing, so runs are nearly instant.
 * Item data is effectively permanent, so we store it in Postgres and never re-fetch it:
 * the database is our cache for this.
 */
@Component
public class ItemMetadataSyncJob {

    private static final Logger log = LoggerFactory.getLogger(ItemMetadataSyncJob.class);

    private final ItemRepository itemRepository;
    private final BattleNetApiClient apiClient;
    private final Clock clock;

    public ItemMetadataSyncJob(ItemRepository itemRepository, BattleNetApiClient apiClient, Clock clock) {
        this.itemRepository = itemRepository;
        this.apiClient = apiClient;
        this.clock = clock;
    }

    // Starts 30s after boot so the first price snapshot is usually stored already.
    @Scheduled(initialDelayString = "PT30S", fixedDelayString = "${ahtracker.poll-interval}")
    public void syncMissingItems() {
        List<Long> missing = itemRepository.findItemIdsMissingMetadata();
        if (missing.isEmpty()) {
            return;
        }
        log.info("Looking up {} items with no name yet", missing.size());

        int done = 0;
        for (long itemId : missing) {
            try {
                Optional<ItemResponse> item = apiClient.fetchItem(itemId);
                // Blizzard occasionally has no data for an id (removed items). Store a
                // placeholder anyway, so we don't ask about it again every 15 minutes.
                itemRepository.save(item
                        .map(r -> new Item(itemId, r.name(),
                                r.quality() == null ? null : r.quality().type(),
                                r.sellPrice(), Instant.now(clock)))
                        .orElseGet(() -> new Item(itemId, "Unknown item " + itemId, null, 0, Instant.now(clock))));
            } catch (Exception e) {
                // Skip this one; it's still "missing", so the next run retries it.
                log.warn("Could not look up item {}: {}", itemId, e.getMessage());
            }
            if (++done % 1000 == 0) {
                log.info("  ...{} / {} items looked up", done, missing.size());
            }
        }
        log.info("Item lookup finished: {} items", missing.size());
    }
}
