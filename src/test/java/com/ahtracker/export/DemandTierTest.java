package com.ahtracker.export;

import org.junit.jupiter.api.Test;

import java.util.stream.LongStream;

import static com.ahtracker.export.PriceExportService.HOT;
import static com.ahtracker.export.PriceExportService.RARELY;
import static com.ahtracker.export.PriceExportService.SLOWLY;
import static com.ahtracker.export.PriceExportService.WELL;
import static com.ahtracker.export.PriceExportService.demandTier;
import static org.assertj.core.api.Assertions.assertThat;

class DemandTierTest {

    /** A market of 100 items selling 1, 2, ... 100 units. */
    private final long[] market = LongStream.rangeClosed(1, 100).toArray();

    @Test
    void itemsAreRankedAgainstTheWholeMarket() {
        assertThat(demandTier(100, market)).isEqualTo(HOT);      // 99% of items sell less
        assertThat(demandTier(91, market)).isEqualTo(HOT);       // 90%
        assertThat(demandTier(90, market)).isEqualTo(WELL);      // 89%
        assertThat(demandTier(61, market)).isEqualTo(WELL);      // 60%
        assertThat(demandTier(60, market)).isEqualTo(SLOWLY);
        assertThat(demandTier(31, market)).isEqualTo(SLOWLY);    // 30%
        assertThat(demandTier(30, market)).isEqualTo(RARELY);
        assertThat(demandTier(1, market)).isEqualTo(RARELY);
    }

    @Test
    void nothingSoldIsAlwaysRarely() {
        assertThat(demandTier(0, new long[] {0, 0, 0})).isEqualTo(RARELY);
    }

    @Test
    void tiesShareATier() {
        // Half the market sells 5, half sells 50: every "50" item beats 50% of items
        long[] twoGroups = LongStream.concat(LongStream.generate(() -> 5).limit(50),
                                             LongStream.generate(() -> 50).limit(50)).toArray();
        assertThat(demandTier(50, twoGroups)).isEqualTo(SLOWLY);
        assertThat(demandTier(5, twoGroups)).isEqualTo(RARELY);
    }
}
