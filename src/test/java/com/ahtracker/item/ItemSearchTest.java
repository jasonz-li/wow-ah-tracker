package com.ahtracker.item;

import com.ahtracker.api.dto.ItemSummary;
import com.ahtracker.pricing.PriceSignalCalculator;
import com.ahtracker.snapshot.ItemPriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit test for ItemQueryService.search(): repository mocked with Mockito. */
@ExtendWith(MockitoExtension.class)
class ItemSearchTest {

    @Mock ItemRepository itemRepository;
    @Mock ItemPriceRepository itemPriceRepository;  // not used by search()
    @Mock PriceSignalCalculator signalCalculator;   // not used by search()

    private ItemQueryService service;

    @BeforeEach
    void setUp() {
        service = new ItemQueryService(itemRepository, itemPriceRepository, signalCalculator, Clock.systemUTC());
    }

    @Test
    void searchTrimsTheNameAndReturnsSummaries() {
        // Arrange
        Item woolCloth = new Item(2592, "Wool Cloth", "COMMON", 33, Instant.now());
        when(itemRepository.findTop20ByNameContainingIgnoreCaseOrderByNameAsc("cloth"))
                .thenReturn(List.of(woolCloth));

        // Act
        List<ItemSummary> results = service.search("    cloth         ");

        // Assert
        assertThat(results).hasSize(1);
        assertThat(results.get(0).name()).isEqualTo("Wool Cloth");
        verify(itemRepository).findTop20ByNameContainingIgnoreCaseOrderByNameAsc("cloth");
    }
}
