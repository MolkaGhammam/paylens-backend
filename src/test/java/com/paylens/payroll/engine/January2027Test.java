package com.paylens.payroll.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The reference cases of the Phase 2 plan: January 2027, 31 days, rule version 2027.1. */
class January2027Test {

    private static Segment days(int from, int to, String salary) {
        return Segment.of(LocalDate.of(2027, 1, from), LocalDate.of(2027, 1, to), Money.of(salary));
    }

    private static PayInput input(PayItem item, String value) {
        return new PayInput(item, new BigDecimal(value));
    }

    private static Payslip pay(Segment segment, boolean head, int children, PayInput... inputs) {
        EmployeeMonth month =
                new EmployeeMonth(List.of(segment), 31, head, children, List.of(inputs));
        return PayrollEngine.calculate(month, Rules2026.version2027());
    }

    private static Payslip full(String salary, boolean head, int children, PayInput... inputs) {
        return pay(days(1, 31, salary), head, children, inputs);
    }

    private static void assertCase(
            Payslip p, String gross, String irpp, String css, String net, String cost) {
        assertThat(p.gross()).hasToString(gross);
        assertThat(p.amount(LineCode.IRPP)).hasToString(irpp);
        assertThat(p.amount(LineCode.CSS)).hasToString(css);
        assertThat(p.net()).hasToString(net);
        assertThat(p.employerCost()).hasToString(cost);
    }

    private static final Payslip AMIRA = full("3000.000", false, 0, input(PayItem.BONUS, "500"));
    private static final Payslip YOUSSEF =
            full("3000.000", false, 0, input(PayItem.OVERTIME, "10"));
    private static final Payslip SARRA =
            full("1850.000", false, 0, input(PayItem.UNPAID_ABSENCE, "2"));
    private static final Payslip WALID =
            pay(days(1, 15, "2400.000"), true, 1, input(PayItem.SALARY_ADVANCE, "200"));
    private static final Payslip HICHEM =
            full("5200.000", true, 3, input(PayItem.EXPENSE_REIMBURSEMENT, "120"));
    private static final Payslip NOUR = full("450.000", false, 0);
    private static final Payslip MEHDI = full("2700.000", false, 0);

    @Test
    void amiraBonusIsTaxedOnce() {
        assertCase(AMIRA, "3500.000", "684.029", "29.945", "2447.226", "4097.450");
        assertThat(AMIRA.amount(LineCode.BONUS)).hasToString("500.000");
        Map<String, Object> irpp = AMIRA.line(LineCode.IRPP).inputs();
        assertThat(irpp.get("regularTax")).hasToString("535.001");
        assertThat(irpp.get("oneOffTax")).hasToString("149.028");
        assertThat(irpp.get("oneOffItems")).isEqualTo(List.of("BONUS"));
    }

    @Test
    void youssefOvertimeAt175Percent() {
        assertThat(YOUSSEF.amount(LineCode.OVERTIME)).hasToString("252.404");
        assertCase(YOUSSEF, "3252.404", "610.232", "27.709", "2299.630", "3807.589");
        Map<String, Object> overtime = YOUSSEF.line(LineCode.OVERTIME).inputs();
        assertThat((BigDecimal) overtime.get("factor")).isEqualByComparingTo("1.75");
        assertThat((BigDecimal) overtime.get("hoursPerMonth")).isEqualByComparingTo("208");
    }

    @Test
    void sarraAbsenceLowersGross() {
        assertThat(SARRA.amount(LineCode.UNPAID_ABSENCE)).hasToString("-142.308");
        assertCase(SARRA, "1707.692", "200.034", "13.835", "1328.518", "1999.195");
    }

    @Test
    void walidLeavesAndHisAdvanceIsTakenBackAfterTax() {
        assertCase(WALID, "1161.290", "81.831", "9.107", "757.939", "1359.522");
        assertThat(WALID.amount(LineCode.SALARY_ADVANCE)).hasToString("-200.000");
        assertThat(WALID.line(LineCode.IRPP).inputs()).doesNotContainKey("oneOffTax");
    }

    @Test
    void hichemReimbursementIsNotSalary() {
        assertCase(HICHEM, "5200.000", "1214.890", "44.800", "3556.950", "6087.640");
    }

    @Test
    void noInputsAndNewJoiner() {
        assertCase(NOUR, "450.000", "0.000", "0.000", "406.440", "526.815");
        assertCase(MEHDI, "2700.000", "452.425", "22.720", "1963.495", "3160.890");
    }

    @Test
    void anAdvanceLargerThanThePayGivesANegativeNet() {
        assertThat(
                        full("450.000", false, 0, input(PayItem.SALARY_ADVANCE, "500"))
                                .net()
                                .isNegative())
                .isTrue();
    }

    @Test
    void januaryTotals() {
        List<Payslip> all = List.of(AMIRA, YOUSSEF, SARRA, WALID, HICHEM, NOUR, MEHDI);
        assertThat(all.stream().map(Payslip::gross).reduce(Money.ZERO, Money::plus))
                .hasToString("17971.386");
        assertThat(all.stream().map(Payslip::net).reduce(Money.ZERO, Money::plus))
                .hasToString("12760.198");
        assertThat(all.stream().map(Payslip::employerCost).reduce(Money.ZERO, Money::plus))
                .hasToString("21039.101");
    }

    @Test
    void linesComeInTheirSections() {
        assertThat(WALID.lines())
                .extracting(PayslipLine::code)
                .containsExactly(
                        LineCode.BASE_SALARY,
                        LineCode.CNSS_EMPLOYEE,
                        LineCode.IRPP,
                        LineCode.CSS,
                        LineCode.SALARY_ADVANCE,
                        LineCode.NET_PAY,
                        LineCode.CNSS_EMPLOYER,
                        LineCode.EMPLOYER_COST);
    }
}
