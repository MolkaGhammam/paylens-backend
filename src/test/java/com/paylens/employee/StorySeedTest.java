package com.paylens.employee;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.money.Money;
import com.paylens.payroll.engine.EmployeeMonth;
import com.paylens.payroll.engine.PayrollEngine;
import com.paylens.period.PayPeriod;
import com.paylens.rules.RuleVersions;
import com.paylens.support.PostgresTestConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * The seed must give the story totals once Sarra is single (Phase 1 decisions): November 11,315.153
 * and December 11,419.432.
 */
@SpringBootTest
@Import(PostgresTestConfig.class)
class StorySeedTest {

    @Autowired EmployeeRepository employees;

    @Autowired SalaryRepository salaries;

    @Autowired RuleVersions rules;

    private Money totalNet(PayPeriod period) {
        List<Salary> all = salaries.findAllByOrderByValidFromDesc();
        return employees.findAll().stream()
                .filter(e -> !e.getHireDate().isAfter(period.lastDay()))
                .map(
                        e -> {
                            Salary salary =
                                    all.stream()
                                            .filter(s -> s.getEmployeeId().equals(e.getId()))
                                            .filter(
                                                    s ->
                                                            !s.getValidFrom()
                                                                    .isAfter(period.firstDay()))
                                            .findFirst()
                                            .orElseThrow();
                            boolean head = e.familySituation() == FamilySituation.HEAD_OF_HOUSEHOLD;
                            int children = e.getChildren() == null ? 0 : e.getChildren();
                            EmployeeMonth month =
                                    new EmployeeMonth(
                                            Money.of(salary.getMonthlyGross()), head, children);
                            return PayrollEngine.calculate(
                                            month, rules.validOn(period.firstDay()).orElseThrow())
                                    .net();
                        })
                .reduce(Money.ZERO, Money::plus);
    }

    @Test
    void novemberTotalNetMatchesTheStory() {
        assertThat(totalNet(PayPeriod.parse("2026-11"))).hasToString("11315.153");
    }

    @Test
    void decemberTotalNetMatchesTheStory() {
        assertThat(totalNet(PayPeriod.parse("2026-12"))).hasToString("11419.432");
    }
}
