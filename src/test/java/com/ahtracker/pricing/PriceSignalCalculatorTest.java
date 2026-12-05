package com.ahtracker.pricing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Your self-check for compare(). Run: .\mvnw.cmd test -Dtest=PriceSignalCalculatorTest */
class PriceSignalCalculatorTest {

    private final PriceSignalCalculator calculator = new PriceSignalCalculator();

    @Test
    void muchCheaperThanUsualIsAGoodTimeToBuy() {
        PriceComparison result = calculator.compare(80, 100);

        assertThat(result.percentDifference()).isEqualTo(-20.0);
        assertThat(result.signal()).isEqualTo(PriceSignal.GOOD_TIME_TO_BUY);
    }

    @Test
    void muchPricierThanUsualIsAGoodTimeToSell() {
        PriceComparison result = calculator.compare(125, 100);

        assertThat(result.percentDifference()).isEqualTo(25.0);
        assertThat(result.signal()).isEqualTo(PriceSignal.GOOD_TIME_TO_SELL);
    }

    @Test
    void smallChangesAreNormal() {
        assertThat(calculator.compare(105, 100).signal()).isEqualTo(PriceSignal.NORMAL);
        assertThat(calculator.compare(95, 100).signal()).isEqualTo(PriceSignal.NORMAL);
        assertThat(calculator.compare(100, 100).percentDifference()).isEqualTo(0.0);
    }

    @Test
    void exactlyTenPercentCountsAsADeal() {
        // Boundaries are where bugs hide: is it < or <= ?
        assertThat(calculator.compare(90, 100).signal()).isEqualTo(PriceSignal.GOOD_TIME_TO_BUY);
        assertThat(calculator.compare(110, 100).signal()).isEqualTo(PriceSignal.GOOD_TIME_TO_SELL);
    }

    @Test
    void keepsTheDecimals() {
        // 1 cheaper out of 3 = -33.33...%, not -33% (that would be integer division)
        assertThat(calculator.compare(2, 3).percentDifference()).isCloseTo(-33.33, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void noBaselineMeansNotEnoughData() {
        PriceComparison result = calculator.compare(500, 0);

        assertThat(result.signal()).isEqualTo(PriceSignal.NOT_ENOUGH_DATA);
        assertThat(result.percentDifference()).isEqualTo(0.0);
    }
}
