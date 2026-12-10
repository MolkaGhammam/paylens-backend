package com.paylens.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void alwaysHasThreeDecimals() {
        assertThat(Money.of("290.4").amount().scale()).isEqualTo(3);
        assertThat(Money.of(3000).toString()).isEqualTo("3000.000");
        assertThat(Money.ZERO.toString()).isEqualTo("0.000");
    }

    @Test
    void currencyIsTunisianDinar() {
        assertThat(Money.of(1).currency().getCurrencyCode()).isEqualTo("TND");
        assertThat(Money.of(1).currency().getDefaultFractionDigits()).isEqualTo(3);
    }

    @Test
    void roundsHalfUpToTheMillimeOnCreation() {
        assertThat(Money.of("1.0005").toString()).isEqualTo("1.001");
        assertThat(Money.of("1.0004").toString()).isEqualTo("1.000");
        assertThat(Money.of("-1.0005").toString()).isEqualTo("-1.001");
    }

    @Test
    void percentMatchesTheWorkedExample() {
        Money gross = Money.of("3000.000");
        assertThat(gross.percent(new BigDecimal("9.68")).toString()).isEqualTo("290.400");
        assertThat(gross.percent(new BigDecimal("17.07")).toString()).isEqualTo("512.100");
    }

    @Test
    void roundsOnceAfterMultiplying() {
        Money annualTaxable = Money.of("30515.200");
        Money css = annualTaxable.percent(new BigDecimal("0.5")).dividedBy(new BigDecimal("12"));
        assertThat(css.toString()).isEqualTo("12.715");
    }

    @Test
    void addsAndSubtractsExactly() {
        Money net =
                Money.of("3000.000")
                        .minus(Money.of("290.400"))
                        .minus(Money.of("535.001"))
                        .minus(Money.of("12.715"));
        assertThat(net.toString()).isEqualTo("2161.884");
        assertThat(Money.of("0.1").plus(Money.of("0.2")).toString()).isEqualTo("0.300");
    }

    @Test
    void dividesWithRounding() {
        assertThat(Money.of("6420.016").dividedBy(new BigDecimal("12")).toString())
                .isEqualTo("535.001");
        assertThatThrownBy(() -> Money.of(1).dividedBy(BigDecimal.ZERO))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void comparesByValueAndEqualsByValue() {
        assertThat(Money.of("5").equals(Money.of("5.000"))).isTrue();
        assertThat(Money.of("5").hashCode()).isEqualTo(Money.of("5.000").hashCode());
        assertThat(Money.of("5").compareTo(Money.of("6"))).isNegative();
        assertThat(Money.of("5").min(Money.of("6")).toString()).isEqualTo("5.000");
        assertThat(Money.of("5").max(Money.of("6")).toString()).isEqualTo("6.000");
    }

    @Test
    void knowsZeroAndNegative() {
        assertThat(Money.ZERO.isZero()).isTrue();
        assertThat(Money.of("-0.001").isNegative()).isTrue();
        assertThat(Money.of("2").negate().toString()).isEqualTo("-2.000");
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> Money.of((BigDecimal) null))
                .isInstanceOf(NullPointerException.class);
    }
}
