package com.paylens.payslip;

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

/** Amira is the demo employee; October and November are approved, December is open. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class PayslipApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    @Autowired JdbcTemplate jdbc;

    private String amira;

    @BeforeEach
    void signIn() throws Exception {
        amira = SignIn.bearer(mvc, json, "amira@medina-co.tn");
    }

    private ResultActions read(String path, String bearer) throws Exception {
        return mvc.perform(get(path).header("Authorization", bearer));
    }

    private void calculateDecember() throws Exception {
        String karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
        Map<String, Object> sarra =
                Map.of(
                        "fullName", "Sarra Mejri",
                        "hireDate", "2025-06-15",
                        "familySituation", "SINGLE",
                        "children", 0);
        mvc.perform(
                        put("/api/employees/0031")
                                .header("Authorization", karim)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(sarra)))
                .andExpect(status().isOk());
        String leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        mvc.perform(post("/api/runs/2026-12/calculate").header("Authorization", leila))
                .andExpect(status().isOk());
    }

    @Test
    void myPayslipsListsApprovedMonthsAndTheOpenOneWithoutAmounts() throws Exception {
        read("/api/me/payslips", amira)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].period").value("2026-12"))
                .andExpect(jsonPath("$[0].status").value("NOT_READY"))
                .andExpect(jsonPath("$[0].netPay").doesNotExist())
                .andExpect(jsonPath("$[1].period").value("2026-11"))
                .andExpect(jsonPath("$[1].netPay").value("2161.884"))
                .andExpect(jsonPath("$[1].paidOn").value("2026-11-30"))
                .andExpect(jsonPath("$[1].comparison.code").value("SALARY_CHANGE"))
                .andExpect(jsonPath("$[1].comparison.difference").value("124.256"))
                .andExpect(jsonPath("$[2].comparison").doesNotExist())
                .andExpect(jsonPath("$[2].netPay").value("2037.628"));
    }

    @Test
    void novemberPayslipHasEveryLineWithItsStoredInputs() throws Exception {
        read("/api/me/payslips/2026-11", amira)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.netPay").value("2161.884"))
                .andExpect(jsonPath("$.gross").value("3000.000"))
                .andExpect(jsonPath("$.taxes").value("547.716"))
                .andExpect(jsonPath("$.ruleVersion").value("2026.1"))
                .andExpect(jsonPath("$.ruleValidFrom").value("2026-01-01"))
                .andExpect(jsonPath("$.calculatedAt").value("2026-11-26T10:30:00Z"))
                .andExpect(jsonPath("$.lines.length()").value(7))
                .andExpect(jsonPath("$.lines[0].code").value("BASE_SALARY"))
                .andExpect(jsonPath("$.lines[1].code").value("CNSS_EMPLOYEE"))
                .andExpect(jsonPath("$.lines[1].section").value("DEDUCTIONS"))
                .andExpect(jsonPath("$.lines[1].amount").value("290.400"))
                .andExpect(jsonPath("$.lines[1].inputs.base").value("3000.000"))
                .andExpect(jsonPath("$.lines[2].inputs.annualTaxable").isString());
    }

    @Test
    void incomeTaxKeepsEveryStepOfItsCalculation() throws Exception {
        read("/api/me/payslips/2026-11", amira)
                .andExpect(jsonPath("$.lines[2].code").value("IRPP"))
                .andExpect(jsonPath("$.lines[2].inputs.annualAfterCnss").value("32515.200000000"))
                .andExpect(jsonPath("$.lines[2].inputs.professionalExpenses").value("2000.000000"))
                .andExpect(jsonPath("$.lines[2].inputs.brackets.length()").value(5))
                .andExpect(jsonPath("$.lines[2].inputs.brackets[4].from").value("30000.000"))
                .andExpect(jsonPath("$.lines[3].inputs.threshold").isString());
    }

    @Test
    void theExplanationIsReadFromStorageNotRecalculated() throws Exception {
        jdbc.update("UPDATE rule_parameter SET value = 0.5 WHERE code = 'CNSS_EMPLOYEE_RATE'");
        read("/api/me/payslips/2026-11", amira)
                .andExpect(jsonPath("$.lines[1].amount").value("290.400"))
                .andExpect(jsonPath("$.lines[1].inputs.rate").value("0.096800"));
    }

    @Test
    void unapprovedPayslipsAreInvisibleToEmployees() throws Exception {
        calculateDecember();
        read("/api/me/payslips/2026-12", amira)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_READY"))
                .andExpect(jsonPath("$.netPay").doesNotExist())
                .andExpect(jsonPath("$.lines").doesNotExist());
        read("/api/me/payslips", amira).andExpect(jsonPath("$[0].netPay").doesNotExist());
    }

    @Test
    void novemberIsComparedWithOctoberAndSaysWhy() throws Exception {
        read("/api/me/payslips/2026-11", amira)
                .andExpect(jsonPath("$.comparison.code").value("SALARY_CHANGE"))
                .andExpect(jsonPath("$.comparison.previousPeriod").value("2026-10"))
                .andExpect(jsonPath("$.comparison.difference").value("124.256"))
                .andExpect(jsonPath("$.comparison.salaryFrom").value("2800.000"))
                .andExpect(jsonPath("$.comparison.salaryTo").value("3000.000"))
                .andExpect(jsonPath("$.comparison.since").value("2026-11-01"));
        read("/api/me/payslips/2026-10", amira).andExpect(jsonPath("$.comparison").doesNotExist());
    }

    @Test
    void theSamePayAsLastMonthSaysSo() throws Exception {
        calculateDecember();
        String leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        read("/api/employees/0042/payslips/2026-12", leila)
                .andExpect(jsonPath("$.comparison.code").value("SAME_AS_PREVIOUS"))
                .andExpect(jsonPath("$.comparison.difference").value("0.000"));
    }

    @Test
    void aMonthWithNoRunIsNotFound() throws Exception {
        read("/api/me/payslips/2026-08", amira)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYSLIP_NOT_FOUND"));
    }

    @Test
    void anEmployeeCannotReadAnotherEmployeesPayslip() throws Exception {
        read("/api/employees/0017/payslips/2026-11", amira).andExpect(status().isForbidden());
    }

    @Test
    void hrAndPayrollReadAnEmployeesPayslip() throws Exception {
        String karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
        read("/api/employees/0042/payslips/2026-11", karim)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value("2161.884"));
        read("/api/me/payslips", karim).andExpect(status().isForbidden());
    }

    @Test
    void payrollSeesACalculatedMonthMarkedNotApproved() throws Exception {
        calculateDecember();
        String leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        read("/api/employees/0017/payslips/2026-12", leila)
                .andExpect(jsonPath("$.status").value("NOT_READY"))
                .andExpect(jsonPath("$.netPay").value("2161.884"));
    }
}
