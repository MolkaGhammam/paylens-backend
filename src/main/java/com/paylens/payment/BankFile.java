package com.paylens.payment;

import com.paylens.money.Money;
import com.paylens.payment.PaymentViews.Due;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * The bank transfer file of ADR-0012: a header, one line per transfer, a trailer. Semicolons, no
 * quotes, CRLF; the caller writes it as UTF-8 without a BOM.
 */
final class BankFile {

    private static final int NAME_LENGTH = 35;

    private BankFile() {}

    /** correction is null for the regular run. */
    static String name(String period, Integer correction) {
        return "paylens-"
                + period
                + (correction == null ? "" : "-c" + correction)
                + "-transfers.csv";
    }

    static String write(String period, Integer correction, String companyRib, List<Due> dues) {
        String count = String.valueOf(dues.size());
        String total = total(dues);
        String run = correction == null ? "R" : "C" + correction;
        String label =
                correction == null
                        ? "SALAIRE " + period
                        : "RAPPEL SALAIRE " + period + " C" + correction;
        StringBuilder file = new StringBuilder();
        line(file, "H", "PAYLENS", period, run, companyRib, count, total);
        for (Due d : dues) {
            line(file, "D", d.number(), bankName(d.fullName()), d.rib(), text(d.amount()), label);
        }
        line(file, "T", count, total);
        return file.toString();
    }

    static String total(List<Due> dues) {
        return text(dues.stream().map(Due::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Banks read plain capitals: accents dropped, at most 35 characters. */
    static String bankName(String fullName) {
        String plain =
                Normalizer.normalize(fullName, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace(';', ' ')
                        .toUpperCase(Locale.ROOT);
        return plain.substring(0, Math.min(plain.length(), NAME_LENGTH)).trim();
    }

    private static String text(BigDecimal amount) {
        return Money.of(amount).toString();
    }

    private static void line(StringBuilder file, String... fields) {
        file.append(String.join(";", fields)).append("\r\n");
    }
}
