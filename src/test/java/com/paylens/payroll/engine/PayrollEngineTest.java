package com.paylens.payroll.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylens.money.Money;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PayrollEngineTest {

    private static Payslip pay(String gross, boolean headOfHousehold, int children) {
        EmployeeMonth month = new EmployeeMonth(Money.of(gross), headOfHousehold, children);
        return PayrollEngine.calculate(month, Rules2026.version());
    }

    private static void assertPayslip(
            Payslip payslip, String irpp, String css, String net, String employerCost) {
        assertThat(payslip.amount(LineCode.IRPP)).hasToString(irpp);
        assertThat(payslip.amount(LineCode.CSS)).hasToString(css);
        assertThat(payslip.net()).hasToString(net);
        assertThat(payslip.employerCost()).hasToString(employerCost);
    }

    @Test
    void singleWithNoChildrenMatchesTheWorkedExample() {
        Payslip payslip = pay("3000.000", false, 0);
        assertThat(payslip.amount(LineCode.CNSS_EMPLOYEE)).hasToString("290.400");
        assertPayslip(payslip, "535.001", "12.715", "2161.884", "3512.100");
    }

    @Test
    void headOfHouseholdWithTwoChildrenPaysLessTax() {
        assertPayslip(pay("3000.000", true, 2), "521.251", "12.506", "2175.843", "3512.100");
    }

    @Test
    void cssAtOnePercentUnderRuleVersion2027() {
        EmployeeMonth amira = new EmployeeMonth(Money.of("3000.000"), false, 0);
        Payslip payslip = PayrollEngine.calculate(amira, Rules2026.version2027());
        assertPayslip(payslip, "535.001", "25.429", "2149.170", "3512.100");
    }

    @Test
    void noCssUnderTheThreshold() {
        assertPayslip(pay("450.000", false, 0), "0.000", "0.000", "406.440", "526.815");
    }

    @Test
    void amiraInOctober() {
        assertPayslip(pay("2800.000", false, 0), "479.521", "11.811", "2037.628", "3277.960");
    }

    @Test
    void sarraInNovember() {
        assertPayslip(pay("1700.000", false, 0), "199.641", "6.909", "1328.890", "1990.190");
    }

    @Test
    void sarraInDecember() {
        assertPayslip(pay("1850.000", false, 0), "230.230", "7.521", "1433.169", "2165.795");
    }

    @Test
    void sarrasRaiseAddsTheDecemberIncrease() {
        Money november = pay("1700.000", false, 0).net();
        Money december = pay("1850.000", false, 0).net();
        assertThat(december.minus(november)).hasToString("104.279");
    }

    @Test
    void childDeductionStopsAtTheMaximum() {
        assertThat(pay("3000.000", true, 6).net()).isEqualTo(pay("3000.000", true, 4).net());
    }

    @Test
    void linesComeInPayslipOrder() {
        assertThat(pay("3000.000", false, 0).lines())
                .extracting(PayslipLine::code)
                .containsExactly(
                        LineCode.BASE_SALARY,
                        LineCode.CNSS_EMPLOYEE,
                        LineCode.IRPP,
                        LineCode.CSS,
                        LineCode.NET_PAY,
                        LineCode.CNSS_EMPLOYER,
                        LineCode.EMPLOYER_COST);
    }

    @Test
    void irppKeepsTheInputsThatExplainIt() {
        Payslip payslip = pay("3000.000", true, 2);
        PayslipLine irpp = payslip.line(LineCode.IRPP);
        assertThat((BigDecimal) irpp.inputs().get("annualAfterCnss"))
                .isEqualByComparingTo("32515.2");
        assertThat((BigDecimal) irpp.inputs().get("professionalExpenses"))
                .isEqualByComparingTo("2000");
        assertThat((BigDecimal) irpp.inputs().get("familyDeduction")).isEqualByComparingTo("500");
        assertThat((BigDecimal) irpp.inputs().get("annualTaxable")).isEqualByComparingTo("30015.2");
        assertThat((List<?>) irpp.inputs().get("brackets")).hasSize(5);
        assertThat(payslip.ruleVersion()).isEqualTo("2026.1");
    }

    @Test
    void grossMustBePositive() {
        assertThatThrownBy(() -> new EmployeeMonth(Money.ZERO, false, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EmployeeMonth(Money.of(1000), false, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
