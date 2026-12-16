package com.paylens.payroll.run;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.PostgresTestConfig;
import com.paylens.support.SignIn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** What the dev profile seeds at startup, through the real services. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class DemoStoryTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    private String leila;

    @BeforeEach
    void signIn() throws Exception {
        leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
    }

    @Test
    void octoberAndNovemberAreApprovedAndDecemberIsADraft() throws Exception {
        mvc.perform(get("/api/runs").header("Authorization", leila))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].period").value("2026-12"))
                .andExpect(jsonPath("$[0].status").value("DRAFT"))
                .andExpect(jsonPath("$[0].toFix").value(1))
                .andExpect(jsonPath("$[1].period").value("2026-11"))
                .andExpect(jsonPath("$[1].status").value("APPROVED"))
                .andExpect(jsonPath("$[2].period").value("2026-10"))
                .andExpect(jsonPath("$[2].status").value("APPROVED"));
    }

    @Test
    void novemberTotalNetIs11315153() throws Exception {
        mvc.perform(get("/api/runs/2026-11").header("Authorization", leila))
                .andExpect(jsonPath("$.totals.headcount").value(6))
                .andExpect(jsonPath("$.totals.net").value("11315.153"))
                .andExpect(jsonPath("$.approval.fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$.approval.at").value("2026-11-27T09:20:00Z"));
    }

    @Test
    void octoberTotalNetIs11190897() throws Exception {
        mvc.perform(get("/api/runs/2026-10").header("Authorization", leila))
                .andExpect(jsonPath("$.totals.net").value("11190.897"))
                .andExpect(jsonPath("$.approval.at").value("2026-10-28T09:00:00Z"));
    }

    @Test
    void sarraStillNeedsHerFamilyForDecember() throws Exception {
        mvc.perform(get("/api/runs/2026-12").header("Authorization", leila))
                .andExpect(jsonPath("$.readyCount").value(5))
                .andExpect(
                        jsonPath("$.employees[?(@.number == '0031')].status")
                                .value("FAMILY_SITUATION_MISSING"));
    }
}
