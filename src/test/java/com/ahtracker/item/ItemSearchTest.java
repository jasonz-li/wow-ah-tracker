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
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * YOUR TURN: write a Mockito unit test for ItemQueryService.search().
 *
 * What search() does (see ItemQueryService):
 *   1. trims spaces off the name ("  cloth " -> "cloth")
 *   2. asks itemRepository.findTop20ByNameContainingIgnoreCaseOrderByNameAsc(name)
 *   3. turns each Item into an ItemSummary(id, name, quality)
 *
 * Run it:  .\mvnw.cmd test -Dtest=ItemSearchTest
 * It fails on purpose until you replace the fail(...) line.
 */
@ExtendWith(MockitoExtension.class)    // switches Mockito on for this class
class ItemSearchTest {

    @Mock ItemRepository itemRepository;            // fake pantry #1
    @Mock ItemPriceRepository itemPriceRepository;  // fake pantry #2 (search doesn't use it)
    @Mock PriceSignalCalculator signalCalculator;   // fake helper (search doesn't use it)

    private ItemQueryService service;               // the REAL chef we're testing

    @BeforeEach
    void setUp() {
        service = new ItemQueryService(itemRepository, itemPriceRepository, signalCalculator, Clock.systemUTC());
    }

    @Test
    void searchTrimsTheNameAndReturnsSummaries() {
        Item woolCloth = new Item(2592, "Wool Cloth", "COMMON", 33, Instant.now());
        when(itemRepository.findTop20ByNameContainingIgnoreCaseOrderByNameAsc("cloth"))
        .thenReturn(List.of(woolCloth));
        List<ItemSummary> results = service.search("    cloth         ");
        assertThat(results).hasSize(1);
        assertThat(results.get(0).name()).isEqualTo("Wool Cloth");
        // ARRANGE (set the scene): program the fake repository.
        //   Make a fake Item, for example:
        //       Item woolCloth = new Item(2592, "Wool Cloth", "COMMON", 33, Instant.now());
        //   Then: "when the repository is asked for "cloth", answer with a list holding woolCloth"
        //       when( itemRepository.<method>("cloth") ).thenReturn( List.of(woolCloth) );

        // ACT (do the thing): call the real service with extra spaces around the name
        //       List<ItemSummary> results = service.search("  cloth  ");

        // ASSERT (check the result):
        //   - results has exactly 1 element                 -> assertThat(results).hasSize(1);
        //   - its name is "Wool Cloth" and its id is 2592    -> assertThat(results.get(0).name()).isEqualTo(...);
        //   - BONUS: prove the spaces were trimmed: the repository was asked for "cloth", not "  cloth  "
        //                                                    -> verify(itemRepository).<method>("cloth");
        verify(itemRepository).findTop20ByNameContainingIgnoreCaseOrderByNameAsc("cloth");
    }
}
