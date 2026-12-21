package com.paylens.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.payment.PaymentViews.Due;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class BankFileTest {

    private static final String COMPANY = "99123000710042026049";

    @Test
    void writesCapitalsWithoutAccents() {
        assertThat(BankFile.bankName("Hédi Zarrouk-Ben Aïcha")).isEqualTo("HEDI ZARROUK-BEN AICHA");
    }

    @Test
    void cutsNamesAtThirtyFiveCharacters() {
        assertThat(BankFile.bankName("Mohamed Amine Ben Abdallah El Mansouri Trabelsi"))
                .isEqualTo("MOHAMED AMINE BEN ABDALLAH EL MANSO")
                .hasSize(35);
    }

    @Test
    void labelsACorrectionAsABackPayment() {
        Due amira =
                new Due(1, "0042", "Amira Ben Salah", "99045000421337004260", amount("119.221"));
        Due youssef =
                new Due(2, "0017", "Youssef Gharbi", "99045000263017072495", amount("90.277"));

        assertThat(BankFile.write("2027-01", 1, COMPANY, List.of(youssef, amira)))
                .isEqualTo(
                        "H;PAYLENS;2027-01;C1;99123000710042026049;2;209.498\r\n"
                                + "D;0017;YOUSSEF GHARBI;99045000263017072495;90.277;RAPPEL SALAIRE 2027-01 C1\r\n"
                                + "D;0042;AMIRA BEN SALAH;99045000421337004260;119.221;RAPPEL SALAIRE 2027-01 C1\r\n"
                                + "T;2;209.498\r\n");
        assertThat(BankFile.name("2027-01", 1)).isEqualTo("paylens-2027-01-c1-transfers.csv");
    }

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
    }
}
