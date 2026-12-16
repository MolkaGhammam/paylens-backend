package com.paylens.payroll.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.PostgresTestConfig;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** US-13: January 2027 with the story's leaver, joiner and five inputs. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class JanuaryRunApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    private Api api;
    private String karim;
    private String leila;

    @BeforeEach
    void storyOfJanuary() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
        api.put(
                karim,
                "/api/employees/0031",
                Map.of(
                        "fullName", "Sarra Mejri",
                        "hireDate", "2025-06-15",
                        "familySituation", "SINGLE",
                        "children", 0));
        api.put(karim, "/api/employees/0023/end-date", Map.of("endDate", "2027-01-15"));
        input("0008", "EXPENSE_REIMBURSEMENT", "120");
        input("0017", "OVERTIME", "10");
        input("0023", "SALARY_ADVANCE", "200");
        input("0031", "UNPAID_ABSENCE", "2");
        input("0042", "BONUS", "500");
        api.post(leila, "/api/runs", Map.of("period", "2027-01")).andExpect(status().isCreated());
    }

    private void input(String number, String item, String value) throws Exception {
        api.put(
                        karim,
                        "/api/periods/2027-01/inputs/%s/%s".formatted(number, item),
                        Map.of("value", value))
                .andExpect(status().isOk());
    }

    @Test
    void stepOneCountsTheInputsAndNotesEachPerson() throws Exception {
        api.get(leila, "/api/runs/2027-01")
                .andExpect(jsonPath("$.inputCount").value(5))
                .andExpect(jsonPath("$.ruleVersion").value("2027.1"))
                .andExpect(jsonPath("$.readyCount").value(7))
                .andExpect(jsonPath("$.employees[2].leavesOn").value("2027-01-15"))
                .andExpect(jsonPath("$.employees[2].inputs[0]").value("SALARY_ADVANCE"))
                .andExpect(jsonPath("$.employees[6].joinedOn").value("2027-01-01"));
    }

    @Test
    void januaryTotalsMatchThePlan() throws Exception {
        api.post(leila, "/api/runs/2027-01/calculate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.headcount").value(7))
                .andExpect(jsonPath("$.totals.gross").value("17971.386"))
                .andExpect(jsonPath("$.totals.net").value("12760.198"))
                .andExpect(jsonPath("$.totals.employerCost").value("21039.101"));
        api.get(leila, "/api/employees/0042/payslips/2027-01")
                .andExpect(jsonPath("$.netPay").value("2447.226"))
                .andExpect(jsonPath("$.lines[1].code").value("BONUS"))
                .andExpect(jsonPath("$.lines[3].inputs.oneOffTax").value("149.028"));
    }

    @Test
    void thePayslipExplainsTheBonusTaxAndTheDaysPaid() throws Exception {
        api.post(leila, "/api/runs/2027-01/calculate", null).andExpect(status().isOk());
        api.get(leila, "/api/employees/0042/payslips/2027-01")
                .andExpect(jsonPath("$.lines[3].code").value("IRPP"))
                .andExpect(jsonPath("$.lines[3].amount").value("684.029"))
                .andExpect(jsonPath("$.lines[3].inputs.regularTax").value("535.001"))
                .andExpect(jsonPath("$.daysPaid").value(31))
                .andExpect(jsonPath("$.daysInPeriod").value(31));
        api.get(leila, "/api/employees/0023/payslips/2027-01")
                .andExpect(jsonPath("$.daysPaid").value(15))
                .andExpect(jsonPath("$.daysInPeriod").value(31));
    }

    @Test
    void whatChangedListsSixPeopleBiggestFirstAndTheCssRate() throws Exception {
        api.post(leila, "/api/runs/2026-12/calculate", null).andExpect(status().isOk());
        api.post(leila, "/api/runs/2026-12/approve", null).andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-01/calculate", null).andExpect(status().isOk());
        String body =
                api.get(leila, "/api/runs/2027-01/changes")
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.previousPeriod").value("2026-12"))
                        .andExpect(jsonPath("$.difference").value("1340.766"))
                        .andExpect(jsonPath("$.lines.length()").value(6))
                        .andExpect(jsonPath("$.lines[0].employeeName").value("Mehdi Karoui"))
                        .andExpect(jsonPath("$.lines[0].reason").value("JOINED"))
                        .andExpect(jsonPath("$.lines[0].on").value("2027-01-01"))
                        .andExpect(jsonPath("$.lines[1].reason").value("LEFT"))
                        .andExpect(jsonPath("$.lines[1].on").value("2027-01-15"))
                        .andExpect(jsonPath("$.lines[1].inputs[0].value").value("200.000"))
                        .andExpect(jsonPath("$.lines[2].employeeName").value("Amira Ben Salah"))
                        .andExpect(jsonPath("$.lines[2].reason").value("INPUT"))
                        .andExpect(jsonPath("$.lines[2].inputs[0].itemCode").value("BONUS"))
                        .andExpect(jsonPath("$.ruleChanges.length()").value(1))
                        .andExpect(jsonPath("$.ruleChanges[0].code").value("CSS_RATE"))
                        .andExpect(jsonPath("$.ruleChanges[0].from").value("0.005"))
                        .andExpect(jsonPath("$.ruleChanges[0].to").value("0.01"))
                        .andExpect(jsonPath("$.ruleChanges[0].version").value("2027.1"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        BigDecimal sum =
                json.readTree(body)
                        .get("lines")
                        .valueStream()
                        .map(l -> new BigDecimal(l.get("difference").asText()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo("1340.766");
        api.get(leila, "/api/runs/2027-01")
                .andExpect(jsonPath("$.comparison.lines.length()").value(6));
        api.get(leila, "/api/employees/0042/payslips/2027-01")
                .andExpect(jsonPath("$.comparison.code").value("NET_CHANGE"))
                .andExpect(jsonPath("$.comparison.difference").value("285.342"));
    }

    @Test
    void changesWaitForTheCalculation() throws Exception {
        api.get(leila, "/api/runs/2027-01/changes")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_CALCULATED"));
    }

    @Test
    void aNegativeNetRefusesTheRunAndSavesNothing() throws Exception {
        api.post(leila, "/api/runs/2027-01/calculate", null).andExpect(status().isOk());
        input("0055", "SALARY_ADVANCE", "500");
        api.post(leila, "/api/runs/2027-01/calculate", null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NEGATIVE_NET"))
                .andExpect(jsonPath("$.employees[0].number").value("0055"))
                .andExpect(jsonPath("$.employees[0].fullName").value("Nour Ayari"));
        Integer saved =
                jdbc.queryForObject(
                        """
                        SELECT count(*) FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                        WHERE r.period = '2027-01'
                        """,
                        Integer.class);
        assertThat(saved).isZero();
        api.get(leila, "/api/runs/2027-01").andExpect(jsonPath("$.status").value("DRAFT"));
    }
}
