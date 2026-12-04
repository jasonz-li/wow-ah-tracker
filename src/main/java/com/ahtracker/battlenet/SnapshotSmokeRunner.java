package com.ahtracker.battlenet;

import com.ahtracker.battlenet.dto.CommoditiesResponse.CommodityAuction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Phase 1 only: fetch one snapshot at startup and log a summary, to prove the
 * auth + fetch path works end to end. Replaced by the @Scheduled job in Phase 2.
 */
@Component
public class SnapshotSmokeRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SnapshotSmokeRunner.class);

    private final BattleNetApiClient apiClient;

    public SnapshotSmokeRunner(BattleNetApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.nanoTime();
        CommoditySnapshot snapshot = apiClient.fetchCommodities();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        List<CommodityAuction> auctions = snapshot.auctions();
        Map<Long, Long> listingsPerItem = auctions.stream()
                .collect(Collectors.groupingBy(a -> a.item().id(), Collectors.counting()));

        log.info("Fetched commodities snapshot in {} ms: {} listings, {} distinct items, last modified {}",
                elapsedMs, auctions.size(), listingsPerItem.size(), snapshot.lastModified());

        listingsPerItem.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> log.info("  item {} has {} listings", e.getKey(), e.getValue()));

        auctions.stream()
                .min(Comparator.comparingLong(CommodityAuction::unitPrice))
                .ifPresent(a -> log.debug("  cheapest listing: item {} at {} copper x {}",
                        a.item().id(), a.unitPrice(), a.quantity()));
    }
}
