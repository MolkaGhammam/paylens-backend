package com.paylens.payroll.run;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Profile dev opens December for the demo; every test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class RunApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    private String leila;

    @BeforeEach
    void signIn() throws Exception {
        leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
    }

    private ResultActions open(String period, String bearer) throws Exception {
        return mvc.perform(
                post("/api/runs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("period", period))));
    }

    private ResultActions december() throws Exception {
        return mvc.perform(get("/api/runs/2026-12").header("Authorization", leila));
    }

    @Test
    void decemberIsOpenAsADraftWithOneEmployeeToFix() throws Exception {
        mvc.perform(get("/api/runs").header("Authorization", leila))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].period").value("2026-12"))
                .andExpect(jsonPath("$[0].status").value("DRAFT"))
                .andExpect(jsonPath("$[0].toFix").value(1));
    }

    @Test
    void decemberHasFiveOfSixReadyAndSarraBlocks() throws Exception {
        december()
                .andExpect(jsonPath("$.ruleVersion").value("2026.1"))
                .andExpect(jsonPath("$.readyCount").value(5))
                .andExpect(jsonPath("$.total").value(6))
                .andExpect(
                        jsonPath("$.employees[?(@.number == '0031')].status")
                                .value("FAMILY_SITUATION_MISSING"))
                .andExpect(jsonPath("$.employees[?(@.number == '0031')].gross").value("1850.000"))
                .andExpect(jsonPath("$.employees[?(@.number == '0061')]").isEmpty());
    }

    @Test
    void checkAgainAfterHrFixesSarraGivesSixOfSix() throws Exception {
        String karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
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
                        .content(json.writeValueAsString(family)));
        december().andExpect(jsonPath("$.readyCount").value(6));
    }

    @Test
    void runIncludesEveryEmployeeActiveDuringThePeriod() throws Exception {
        open("2026-09", leila)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.total").value(6))
                .andExpect(jsonPath("$.employees[?(@.number == '0031')].gross").value("1700.000"));
    }

    @Test
    void secondRunForSamePeriodIsRefused() throws Exception {
        open("2026-12", leila)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_ALREADY_EXISTS"));
    }

    @Test
    void january2027OpensWithRuleVersion2027() throws Exception {
        open("2027-01", leila)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ruleVersion").value("2027.1"))
                .andExpect(jsonPath("$.total").value(7));
    }

    @Test
    void openingA2028RunIsRefused() throws Exception {
        open("2028-01", leila)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NO_RULE_VERSION"));
    }

    @Test
    void aPeriodMustLookLikeAMonth() throws Exception {
        open("2026-13", leila)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));
    }

    @Test
    void unknownRunIsNotFound() throws Exception {
        mvc.perform(get("/api/runs/2026-08").header("Authorization", leila))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUN_NOT_FOUND"));
    }

    @Test
    void hrCannotOpenARun() throws Exception {
        open("2026-09", SignIn.bearer(mvc, json, "karim@medina-co.tn"))
                .andExpect(status().isForbidden());
    }
}
