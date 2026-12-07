package com.ahtracker.item;

import com.ahtracker.api.ItemNotFoundException;
import com.ahtracker.api.dto.CurrentPriceResponse;
import com.ahtracker.api.dto.CurrentPriceResponse.Comparison;
import com.ahtracker.api.dto.CurrentPriceResponse.SellChannel;
import com.ahtracker.api.dto.CurrentPriceResponse.VendorComparison;
import com.ahtracker.api.dto.ItemSummary;
import com.ahtracker.api.dto.PriceHistoryResponse;
import com.ahtracker.pricing.PriceComparison;
import com.ahtracker.pricing.PriceSignal;
import com.ahtracker.pricing.PriceSignalCalculator;
import com.ahtracker.snapshot.ItemPriceRepository;
import com.ahtracker.snapshot.PriceBaseline;
import com.ahtracker.snapshot.PricePoint;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Answers the questions the REST endpoints ask. Turns database rows into the
 * response objects (DTOs) the API returns.
 */
@Service
public class ItemQueryService {

    /** Need at least ~a day of hourly snapshots before calling anything "usual". */
    static final int MIN_DATA_POINTS = 24;

    /** Blizzard keeps 5% of every auction house sale. */
    static final int AUCTION_HOUSE_CUT_PERCENT = 5;

    private final ItemRepository itemRepository;
    private final ItemPriceRepository itemPriceRepository;
    private final PriceSignalCalculator signalCalculator;
    private final Clock clock;

    public ItemQueryService(ItemRepository itemRepository,
                            ItemPriceRepository itemPriceRepository,
                            PriceSignalCalculator signalCalculator,
                            Clock clock) {
        this.itemRepository = itemRepository;
        this.itemPriceRepository = itemPriceRepository;
        this.signalCalculator = signalCalculator;
        this.clock = clock;
    }

    public List<ItemSummary> search(String name) {
        return itemRepository.findTop20ByNameContainingIgnoreCaseOrderByNameAsc(name.trim()).stream()
                .map(i -> new ItemSummary(i.getId(), i.getName(), i.getQuality()))
                .toList();
    }

    public CurrentPriceResponse current(long itemId, int auctionHouseId) {
        PricePoint latest = itemPriceRepository.findLatest(auctionHouseId, itemId)
                .orElseThrow(() -> new ItemNotFoundException(itemId));
        Optional<Item> item = itemRepository.findById(itemId);
        Instant now = Instant.now(clock);

        return new CurrentPriceResponse(
                itemId,
                auctionHouseId,
                item.map(Item::getName).orElse("Unknown item " + itemId),
                item.map(Item::getQuality).orElse(null),
                latest.time(),
                latest.minPrice(),
                latest.marketPrice(),
                latest.medianPrice(),
                latest.totalQuantity(),
                compareToUsual(auctionHouseId, itemId, latest.marketPrice(), now.minus(Duration.ofDays(7))),
                compareToUsual(auctionHouseId, itemId, latest.marketPrice(), now.minus(Duration.ofDays(30))),
                item.map(i -> compareWithVendor(latest.marketPrice(), i.getVendorSellPrice())).orElse(null));
    }

    public PriceHistoryResponse history(long itemId, int auctionHouseId, int days) {
        if (itemPriceRepository.findLatest(auctionHouseId, itemId).isEmpty()) {
            throw new ItemNotFoundException(itemId);
        }
        Instant since = Instant.now(clock).minus(Duration.ofDays(days));
        String name = itemRepository.findById(itemId).map(Item::getName).orElse("Unknown item " + itemId);
        return new PriceHistoryResponse(itemId, auctionHouseId, name, days,
                itemPriceRepository.findHistory(auctionHouseId, itemId, since));
    }

    private Comparison compareToUsual(int auctionHouseId, long itemId, long currentPrice, Instant since) {
        PriceBaseline baseline = itemPriceRepository.findBaseline(auctionHouseId, itemId, since);
        if (baseline.averageMarketPrice() == null) {
            return new Comparison(null, 0, 0, PriceSignal.NOT_ENOUGH_DATA);
        }

        PriceComparison comparison = signalCalculator.compare(currentPrice, baseline.averageMarketPrice());
        // With only a few hours of history, "usual" means very little: still show the
        // percentage, but don't give a buy/sell verdict yet.
        PriceSignal signal = baseline.dataPoints() >= MIN_DATA_POINTS
                ? comparison.signal()
                : PriceSignal.NOT_ENOUGH_DATA;

        return new Comparison(baseline.averageMarketPrice(), baseline.dataPoints(),
                comparison.percentDifference(), signal);
    }

    /** Is it worth listing on the AH, or should you just sell to a vendor? (Ignores the small listing deposit.) */
    static VendorComparison compareWithVendor(long marketPrice, long vendorSellPrice) {
        long auctionAfterCut = marketPrice * (100 - AUCTION_HOUSE_CUT_PERCENT) / 100;
        SellChannel best = vendorSellPrice > auctionAfterCut ? SellChannel.VENDOR : SellChannel.AUCTION_HOUSE;
        return new VendorComparison(vendorSellPrice, auctionAfterCut, best,
                Math.abs(auctionAfterCut - vendorSellPrice));
    }
}
