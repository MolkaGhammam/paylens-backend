package com.paylens.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.money.Money;
import com.paylens.payroll.engine.EmployeeMonth;
import com.paylens.payroll.engine.LineCode;
import com.paylens.payroll.engine.PayrollEngine;
import com.paylens.payroll.engine.Payslip;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.support.PostgresTestConfig;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfig.class)
class RuleVersionsTest {

    @Autowired RuleVersions ruleVersions;

    private RuleVersion december2026() {
        return ruleVersions.validOn(LocalDate.of(2026, 12, 1)).orElseThrow();
    }

    @Test
    void decemberUsesRuleVersion2026() {
        RuleVersion rules = december2026();
        assertThat(rules.version()).isEqualTo("2026.1");
        assertThat(rules.brackets()).hasSize(8);
        assertThat(rules.brackets().getLast().upperBound()).isNull();
    }

    @Test
    void storedRulesReproduceTheWorkedExample() {
        EmployeeMonth amira = new EmployeeMonth(Money.of("3000.000"), false, 0);
        EmployeeMonth headWithTwoChildren = new EmployeeMonth(Money.of("3000.000"), true, 2);
        assertThat(PayrollEngine.calculate(amira, december2026()).net()).hasToString("2161.884");
        assertThat(PayrollEngine.calculate(headWithTwoChildren, december2026()).net())
                .hasToString("2175.843");
    }

    @Test
    void storedInputsUsePlainNumbers() {
        EmployeeMonth head = new EmployeeMonth(Money.of("3000.000"), true, 2);
        Payslip payslip = PayrollEngine.calculate(head, december2026());
        Map<String, Object> irpp = payslip.line(LineCode.IRPP).inputs();
        Map<String, Object> css = payslip.line(LineCode.CSS).inputs();
        assertThat(irpp.get("professionalExpenses")).hasToString("2000.000000");
        assertThat(irpp.get("familyDeduction")).hasToString("500.000000");
        assertThat(css.get("threshold")).hasToString("5000.000000");
    }

    @Test
    void noRuleVersionFor2028() {
        assertThat(ruleVersions.validOn(LocalDate.of(2028, 1, 1))).isEmpty();
    }

    @Test
    void januaryUsesRuleVersion2027WithCssAtOnePercent() {
        RuleVersion rules = ruleVersions.validOn(LocalDate.of(2027, 1, 1)).orElseThrow();
        assertThat(rules.version()).isEqualTo("2027.1");
        assertThat(rules.cssRate()).isEqualByComparingTo("0.01");
        assertThat(rules.brackets()).isEqualTo(december2026().brackets());
        assertThat(rules.hoursPerMonth()).isEqualByComparingTo("208");
        assertThat(rules.overtimePremium()).isEqualByComparingTo("0.75");
        assertThat(rules.daysPerMonth()).isEqualByComparingTo("26");
        EmployeeMonth amira = new EmployeeMonth(Money.of("3000.000"), false, 0);
        assertThat(PayrollEngine.calculate(amira, rules).net()).hasToString("2149.170");
    }

    @Test
    void version2026KeepsItsValuesAndGetsTheNewParameters() {
        RuleVersion rules = december2026();
        assertThat(rules.cssRate()).isEqualByComparingTo("0.005");
        assertThat(rules.hoursPerMonth()).isEqualByComparingTo("208");
    }
}
