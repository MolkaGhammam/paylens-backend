package com.paylens.rules;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.PostgresTestConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** US-15: payroll sees both rule versions side by side. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class RuleVersionApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private Api api;

    @BeforeEach
    void setUp() {
        api = new Api(mvc, json);
    }

    @Test
    void listsBothVersionsOldestFirst() throws Exception {
        api.get(api.bearer("leila@medina-co.tn"), "/api/rule-versions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].version").value("2026.1"))
                .andExpect(jsonPath("$[0].validTo").value("2026-12-31"))
                .andExpect(jsonPath("$[0].cssRate").value("0.005"))
                .andExpect(jsonPath("$[0].cnssEmployeeRate").value("0.0968"))
                .andExpect(jsonPath("$[0].professionalExpensesCap").value("2000.000"))
                .andExpect(jsonPath("$[0].irpp.brackets").value(8))
                .andExpect(jsonPath("$[0].irpp.highestRate").value("0.4"))
                .andExpect(jsonPath("$[0].hoursPerMonth").value(208))
                .andExpect(jsonPath("$[1].version").value("2027.1"))
                .andExpect(jsonPath("$[1].cssRate").value("0.01"))
                .andExpect(jsonPath("$[1].overtimePremium").value("0.75"));
    }

    @Test
    void oneVersionByItsCode() throws Exception {
        String leila = api.bearer("leila@medina-co.tn");
        api.get(leila, "/api/rule-versions/2027.1")
                .andExpect(jsonPath("$.validFrom").value("2027-01-01"));
        api.get(leila, "/api/rule-versions/2030.1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RULE_VERSION_NOT_FOUND"));
    }

    @Test
    void onlyPayrollReadsTheRules() throws Exception {
        api.get(api.bearer("karim@medina-co.tn"), "/api/rule-versions")
                .andExpect(status().isForbidden());
    }

    @Test
    void decemberStaysOnTheRulesOf2026() throws Exception {
        api.get(api.bearer("leila@medina-co.tn"), "/api/runs/2026-12")
                .andExpect(jsonPath("$.ruleVersion").value("2026.1"));
    }
}
