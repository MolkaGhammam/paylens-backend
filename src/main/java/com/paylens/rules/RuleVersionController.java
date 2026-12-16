package com.paylens.rules;

import com.paylens.api.ApiException;
import com.paylens.money.Money;
import com.paylens.payroll.engine.IrppBracket;
import com.paylens.payroll.engine.RuleVersion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The rule versions, side by side, for the payroll rules screen. Rates are fractions. */
@RestController
class RuleVersionController {

    private final RuleVersions versions;

    RuleVersionController(RuleVersions versions) {
        this.versions = versions;
    }

    record Irpp(int brackets, String lowestRate, String highestRate) {}

    record View(
            String version,
            LocalDate validFrom,
            LocalDate validTo,
            String cnssEmployeeRate,
            String cnssEmployerRate,
            String professionalExpensesRate,
            String professionalExpensesCap,
            String headOfHousehold,
            String perChild,
            int maxChildren,
            Irpp irpp,
            String cssRate,
            String cssThreshold,
            int hoursPerMonth,
            String overtimePremium,
            int daysPerMonth) {}

    @GetMapping("/api/rule-versions")
    List<View> all() {
        return versions.all().stream().map(RuleVersionController::view).toList();
    }

    @GetMapping("/api/rule-versions/{version}")
    View one(@PathVariable String version) {
        return versions.byVersion(version)
                .map(RuleVersionController::view)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.NOT_FOUND, "RULE_VERSION_NOT_FOUND"));
    }

    private static View view(RuleVersion v) {
        List<BigDecimal> rates = v.brackets().stream().map(IrppBracket::rate).sorted().toList();
        return new View(
                v.version(),
                v.validFrom(),
                v.validTo(),
                rate(v.cnssEmployeeRate()),
                rate(v.cnssEmployerRate()),
                rate(v.proExpensesRate()),
                Money.of(v.proExpensesCap()).toString(),
                Money.of(v.headOfHousehold()).toString(),
                Money.of(v.child()).toString(),
                v.childMax(),
                new Irpp(rates.size(), rate(rates.getFirst()), rate(rates.getLast())),
                rate(v.cssRate()),
                Money.of(v.cssThreshold()).toString(),
                v.hoursPerMonth().intValueExact(),
                rate(v.overtimePremium()),
                v.daysPerMonth().intValueExact());
    }

    private static String rate(BigDecimal value) {
        BigDecimal plain = value.stripTrailingZeros();
        return (plain.scale() < 0 ? plain.setScale(0) : plain).toPlainString();
    }
}
