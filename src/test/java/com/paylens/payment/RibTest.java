package com.paylens.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylens.api.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RibTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "99123000412008015856",
                "99045000263017072495",
                "99210000884023039138",
                "99123000557031086644",
                "99045000421337004260",
                "99210000119055061374",
                "99123000331061027752",
                "99123000710042026049"
            })
    void acceptsEveryRibOfTheStory(String rib) {
        assertThat(Rib.parse(rib)).isEqualTo(rib);
    }

    @Test
    void removesTheSpacesBanksPrint() {
        assertThat(Rib.parse("99 123 0003310610277 52")).isEqualTo("99123000331061027752");
    }

    @Test
    void refusesMehdisTypoByItsKey() {
        assertThatThrownBy(() -> Rib.parse("99123000331061027725"))
                .isInstanceOf(ApiException.class)
                .hasMessage("RIB_KEY_INVALID");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"", "9912300033106102775", "991230003310610277522", "99123000331061O27752"})
    void refusesAnythingButTwentyDigits(String rib) {
        assertThatThrownBy(() -> Rib.parse(rib)).hasMessage("RIB_FORMAT_INVALID");
    }

    @Test
    void refusesNull() {
        assertThatThrownBy(() -> Rib.parse(null)).hasMessage("RIB_FORMAT_INVALID");
    }

    @Test
    void computesTheKeyAs97MinusTheRemainder() {
        assertThat(Rib.key("991230003310610277")).isEqualTo(52);
        assertThat(Rib.key("000000000000000000")).isEqualTo(97);
    }
}
