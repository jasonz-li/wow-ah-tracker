package com.ahtracker.item;

import com.ahtracker.api.ItemNotFoundException;
import com.ahtracker.api.dto.CurrentPriceResponse;
import com.ahtracker.api.dto.CurrentPriceResponse.SellChannel;
import com.ahtracker.pricing.PriceComparison;
import com.ahtracker.pricing.PriceSignal;
import com.ahtracker.pricing.PriceSignalCalculator;
import com.ahtracker.snapshot.ItemPriceRepository;
import com.ahtracker.snapshot.PriceBaseline;
import com.ahtracker.snapshot.PricePoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test for ItemQueryService. No database, no Spring: every collaborator is
 * a Mockito mock (a stand-in we program with "when X is asked, answer Y").
 * That lets us test the service's own decisions, fast and in isolation.
 */
@ExtendWith(MockitoExtension.class)
class ItemQueryServiceTest {

    private static final long WOOL_CLOTH = 2592;
    private static final int HORDE_AH = 113;
    private static final Instant NOW = Instant.parse("2026-12-05T18:00:00Z");

    @Mock ItemRepository itemRepository;
    @Mock ItemPriceRepository itemPriceRepository;
    @Mock PriceSignalCalculator signalCalculator;

    private ItemQueryService service;

    @BeforeEach
    void setUp() {
        // A frozen clock: "now" is always the same, so results never depend on when the test runs
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new ItemQueryService(itemRepository, itemPriceRepository, signalCalculator, fixedClock);
    }

    private PricePoint latestPrice(long marketPrice) {
        return new PricePoint(NOW, marketPrice - 1, marketPrice, marketPrice + 5, 1_000);
    }

    @Test
    void currentThrowsNotFoundForAnItemThatWasNeverListed() {
        when(itemPriceRepository.findLatest(HORDE_AH, 999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.current(999L, HORDE_AH))
                .isInstanceOf(ItemNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    void currentPassesTheCalculatorsVerdictThroughWhenThereIsEnoughHistory() {
        when(itemPriceRepository.findLatest(HORDE_AH, WOOL_CLOTH)).thenReturn(Optional.of(latestPrice(80)));
        when(itemRepository.findById(WOOL_CLOTH)).thenReturn(Optional.empty());
        when(itemPriceRepository.findBaseline(eq(HORDE_AH), eq(WOOL_CLOTH), any())).thenReturn(new PriceBaseline(100L, 168));
        when(signalCalculator.compare(80, 100)).thenReturn(new PriceComparison(-20.0, PriceSignal.GOOD_TIME_TO_BUY));

        CurrentPriceResponse response = service.current(WOOL_CLOTH, HORDE_AH);

        assertThat(response.vs7Days().signal()).isEqualTo(PriceSignal.GOOD_TIME_TO_BUY);
        assertThat(response.vs7Days().percentDifference()).isEqualTo(-20.0);
        assertThat(response.vs7Days().usualPrice()).isEqualTo(100L);
        // And it compared the MARKET price (80), not the min or median
        verify(signalCalculator, org.mockito.Mockito.times(2)).compare(80, 100);
    }

    @Test
    void currentRefusesToGiveAVerdictWithOnlyAFewHoursOfHistory() {
        when(itemPriceRepository.findLatest(HORDE_AH, WOOL_CLOTH)).thenReturn(Optional.of(latestPrice(80)));
        when(itemRepository.findById(WOOL_CLOTH)).thenReturn(Optional.empty());
        when(itemPriceRepository.findBaseline(eq(HORDE_AH), eq(WOOL_CLOTH), any())).thenReturn(new PriceBaseline(100L, 3));
        when(signalCalculator.compare(80, 100)).thenReturn(new PriceComparison(-20.0, PriceSignal.GOOD_TIME_TO_BUY));

        CurrentPriceResponse response = service.current(WOOL_CLOTH, HORDE_AH);

        assertThat(response.vs7Days().signal()).isEqualTo(PriceSignal.NOT_ENOUGH_DATA);
        assertThat(response.vs7Days().percentDifference()).isEqualTo(-20.0); // still shown
    }

    @Test
    void currentDoesNotCallTheCalculatorWhenThereIsNoHistoryAtAll() {
        when(itemPriceRepository.findLatest(HORDE_AH, WOOL_CLOTH)).thenReturn(Optional.of(latestPrice(80)));
        when(itemRepository.findById(WOOL_CLOTH)).thenReturn(Optional.empty());
        when(itemPriceRepository.findBaseline(eq(HORDE_AH), eq(WOOL_CLOTH), any())).thenReturn(new PriceBaseline(null, 0));

        CurrentPriceResponse response = service.current(WOOL_CLOTH, HORDE_AH);

        assertThat(response.vs30Days().signal()).isEqualTo(PriceSignal.NOT_ENOUGH_DATA);
        verify(signalCalculator, never()).compare(anyLong(), anyLong());
    }

    @Test
    void vendorWinsWhenItPaysMoreThanTheAuctionHouseAfterItsCut() {
        // AH market price 100c -> you keep 95c after the 5% cut. Vendor pays 99c.
        var result = ItemQueryService.compareWithVendor(100, 99);

        assertThat(result.auctionHouseAfterCut()).isEqualTo(95);
        assertThat(result.bestPlaceToSell()).isEqualTo(SellChannel.VENDOR);
        assertThat(result.extraCopper()).isEqualTo(4);
    }

    @Test
    void auctionHouseWinsForValuableItems() {
        var result = ItemQueryService.compareWithVendor(138_400, 4); // Small Egg-ish: 13.84g vs 4c

        assertThat(result.bestPlaceToSell()).isEqualTo(SellChannel.AUCTION_HOUSE);
        assertThat(result.extraCopper()).isEqualTo(131_480 - 4);
    }
}
