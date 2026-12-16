package com.paylens.payroll.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylens.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Base salary for the days employed, January 2027 (31 days), rule version 2027.1. */
class SegmentsTest {

    private static Segment january(int from, int to, String salary) {
        return Segment.of(LocalDate.of(2027, 1, from), LocalDate.of(2027, 1, to), Money.of(salary));
    }

    private static Payslip pay(List<Segment> segments, boolean head, int children) {
        EmployeeMonth month = new EmployeeMonth(segments, 31, head, children);
        return PayrollEngine.calculate(month, Rules2026.version2027());
    }

    @Test
    void walidLeavingOnThe15thIsPaid15Of31Days() {
        Payslip walid = pay(List.of(january(1, 15, "2400.000")), true, 1);
        assertThat(walid.gross()).hasToString("1161.290");
        assertThat(walid.amount(LineCode.CNSS_EMPLOYEE)).hasToString("112.413");
        assertThat(walid.amount(LineCode.IRPP)).hasToString("81.831");
        assertThat(walid.amount(LineCode.CSS)).hasToString("9.107");
        assertThat(walid.employerCost()).hasToString("1359.522");
    }

    @Test
    void aRaiseOnThe16thSplitsTheMonth() {
        Payslip raised =
                pay(List.of(january(1, 15, "3000.000"), january(16, 31, "3300.000")), false, 0);
        assertThat(raised.gross()).hasToString("3154.839");
        assertThat(raised.amount(LineCode.IRPP)).hasToString("581.152");
        assertThat(raised.amount(LineCode.CSS)).hasToString("26.828");
        assertThat(raised.net()).hasToString("2241.471");
        assertThat(raised.employerCost()).hasToString("3693.370");
    }

    @Test
    void aFullMonthPaysTheMonthlySalary() {
        Payslip mehdi = pay(List.of(january(1, 31, "2700.000")), false, 0);
        assertThat(mehdi.gross()).hasToString("2700.000");
        assertThat(mehdi.net()).hasToString("1963.495");
    }

    @Test
    void baseSalaryKeepsEachSegment() {
        Payslip walid = pay(List.of(january(1, 15, "2400.000")), true, 1);
        Map<String, Object> inputs = walid.line(LineCode.BASE_SALARY).inputs();
        assertThat(inputs).containsEntry("daysInMonth", 31);
        assertThat((List<?>) inputs.get("segments"))
                .singleElement()
                .isEqualTo(
                        Map.of(
                                "from",
                                "2027-01-01",
                                "to",
                                "2027-01-15",
                                "salary",
                                Money.of("2400.000").amount(),
                                "days",
                                15));
    }

    @Test
    void cannotPayMoreDaysThanTheMonthHas() {
        assertThatThrownBy(
                        () -> new EmployeeMonth(List.of(january(1, 31, "1000.000")), 30, false, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
