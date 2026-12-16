package com.paylens.payroll.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.PostgresTestConfig;
import com.paylens.support.SignIn;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class CalculateApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    @Autowired JdbcTemplate jdbc;

    private String leila;
    private String karim;

    @BeforeEach
    void signIn() throws Exception {
        leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
    }

    private ResultActions calculate(String bearer) throws Exception {
        return mvc.perform(post("/api/runs/2026-12/calculate").header("Authorization", bearer));
    }

    private void fixSarra() throws Exception {
        Map<String, Object> family =
                Map.of(
                        "fullName", "Sarra Mejri",
                        "hireDate", "2025-06-15",
                        "familySituation", "SINGLE",
                        "children", 0);
        mvc.perform(
                        put("/api/employees/0031")
                                .header("Authorization", karim)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(family)))
                .andExpect(status().isOk());
    }

    private int payslipRows() {
        return jdbc.queryForObject(
                """
                SELECT count(*) FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                WHERE r.period = '2026-12'
                """,
                Integer.class);
    }

    @Test
    void refusedWhileSomeoneIsNotReady() throws Exception {
        calculate(leila)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_READY"));
        assertThat(payslipRows()).isZero();
    }

    @Test
    void decemberTotalsMatchTheEngine() throws Exception {
        fixSarra();
        calculate(leila)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.totals.headcount").value(6))
                .andExpect(jsonPath("$.totals.gross").value("15900.000"))
                .andExpect(jsonPath("$.totals.net").value("11419.432"))
                .andExpect(jsonPath("$.totals.employerCost").value("18614.130"));
        mvc.perform(get("/api/runs").header("Authorization", leila))
                .andExpect(jsonPath("$[0].status").value("CALCULATED"))
                .andExpect(jsonPath("$[0].totalNet").value("11419.432"));
    }

    @Test
    void decemberIsComparedWithNovember() throws Exception {
        fixSarra();
        calculate(leila)
                .andExpect(jsonPath("$.comparison.previousPeriod").value("2026-11"))
                .andExpect(jsonPath("$.comparison.difference").value("104.279"))
                .andExpect(jsonPath("$.comparison.changes.length()").value(1))
                .andExpect(jsonPath("$.comparison.changes[0].employeeName").value("Sarra Mejri"))
                .andExpect(jsonPath("$.comparison.changes[0].from").value("1700.000"))
                .andExpect(jsonPath("$.comparison.changes[0].to").value("1850.000"));
    }

    @Test
    void storesEveryLineWithItsExactInputs() throws Exception {
        fixSarra();
        calculate(leila).andExpect(status().isOk());
        String youssef =
                """
                SELECT l.amount FROM payslip_line l
                JOIN payslip p ON p.id = l.payslip_id
                JOIN employee e ON e.id = p.employee_id
                JOIN payroll_run r ON r.id = p.run_id
                WHERE r.period = '2026-12' AND e.number = '0017' AND l.code = ?
                """;
        assertThat(jdbc.queryForObject(youssef, String.class, "NET_PAY")).isEqualTo("2161.884");
        String inputs =
                jdbc.queryForObject(
                        youssef.replace("l.amount", "l.inputs::text"), String.class, "IRPP");
        assertThat(inputs).contains("annualTaxable", "brackets").doesNotContain("E+");
        String cnss =
                jdbc.queryForObject(
                        youssef.replace("l.amount", "l.inputs::text"),
                        String.class,
                        "CNSS_EMPLOYEE");
        assertThat(cnss).contains("\"base\": \"3000.000\"");
    }

    @Test
    void recalculatingReplacesNeverDuplicates() throws Exception {
        fixSarra();
        calculate(leila).andExpect(status().isOk());
        calculate(leila)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.headcount").value(6))
                .andExpect(jsonPath("$.totals.net").value("11419.432"));
        assertThat(payslipRows()).isEqualTo(6);
        assertThat(
                        jdbc.queryForObject(
                                """
                                SELECT count(*) FROM payslip_line l
                                JOIN payslip p ON p.id = l.payslip_id
                                JOIN payroll_run r ON r.id = p.run_id WHERE r.period = '2026-12'
                                """,
                                Integer.class))
                .isEqualTo(6 * 7);
    }

    @Test
    void anEmployeeEditSendsTheRunBackToDraft() throws Exception {
        fixSarra();
        calculate(leila).andExpect(status().isOk());
        fixSarra();
        mvc.perform(get("/api/runs/2026-12").header("Authorization", leila))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.totals").doesNotExist());
        assertThat(payslipRows()).isZero();
    }

    @Test
    void onlyPayrollCanCalculate() throws Exception {
        calculate(karim).andExpect(status().isForbidden());
    }
}
