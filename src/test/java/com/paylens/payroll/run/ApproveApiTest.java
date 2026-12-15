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
import jakarta.persistence.EntityManager;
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
class ApproveApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    @Autowired JdbcTemplate jdbc;

    @Autowired EntityManager entities;

    private String leila;
    private String karim;

    @BeforeEach
    void signIn() throws Exception {
        leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
    }

    /**
     * Flushes so SQL reads (the period lock, the checks below) see the change, as after a commit.
     */
    private ResultActions runAction(String action, String bearer) throws Exception {
        ResultActions result =
                mvc.perform(post("/api/runs/2026-12/" + action).header("Authorization", bearer));
        entities.flush();
        return result;
    }

    private ResultActions editSarra(String hireDate) throws Exception {
        Map<String, Object> sarra =
                Map.of(
                        "fullName",
                        "Sarra Mejri",
                        "hireDate",
                        hireDate,
                        "familySituation",
                        "SINGLE",
                        "children",
                        0);
        return mvc.perform(
                put("/api/employees/0031")
                        .header("Authorization", karim)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(sarra)));
    }

    private void calculateDecember() throws Exception {
        editSarra("2025-06-15").andExpect(status().isOk());
        runAction("calculate", leila).andExpect(status().isOk());
    }

    @Test
    void approverAndTimeAreStored() throws Exception {
        calculateDecember();
        runAction("approve", leila)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approval.fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$.approval.at").isNotEmpty())
                .andExpect(jsonPath("$.totals.net").value("11419.432"));
        Map<String, Object> row =
                jdbc.queryForMap(
                        """
                        SELECT u.username, r.approved_at FROM payroll_run r
                        JOIN app_user u ON u.id = r.approved_by WHERE r.period = '2026-12'
                        """);
        assertThat(row.get("username")).isEqualTo("leila@medina-co.tn");
        assertThat(row.get("approved_at")).isNotNull();
    }

    @Test
    void onlyACalculatedRunCanBeApproved() throws Exception {
        runAction("approve", leila)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_CALCULATED"));
    }

    @Test
    void approvingTwiceIsRefused() throws Exception {
        calculateDecember();
        runAction("approve", leila).andExpect(status().isOk());
        runAction("approve", leila)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_APPROVED"));
    }

    @Test
    void recalculateIsRefusedAfterApproval() throws Exception {
        calculateDecember();
        runAction("approve", leila).andExpect(status().isOk());
        runAction("calculate", leila)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_APPROVED"));
    }

    @Test
    void employeeEditsInTheApprovedMonthAreRefused() throws Exception {
        calculateDecember();
        runAction("approve", leila).andExpect(status().isOk());
        editSarra("2026-12-10")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERIOD_LOCKED"));
    }

    @Test
    void aLaterEditLeavesTheApprovedRunAndItsPayslipsAlone() throws Exception {
        calculateDecember();
        runAction("approve", leila).andExpect(status().isOk());
        editSarra("2025-06-15").andExpect(status().isOk());
        mvc.perform(get("/api/runs/2026-12").header("Authorization", leila))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.totals.headcount").value(6));
    }

    @Test
    void approveIsForbiddenForHr() throws Exception {
        runAction("approve", karim).andExpect(status().isForbidden());
    }
}
