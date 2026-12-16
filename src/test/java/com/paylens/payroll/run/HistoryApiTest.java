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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class HistoryApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    private String leila;
    private String karim;

    @BeforeEach
    void signIn() throws Exception {
        leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
    }

    private ResultActions events(String period) throws Exception {
        return mvc.perform(get("/api/runs/" + period + "/events").header("Authorization", leila));
    }

    private void runAction(String action) throws Exception {
        mvc.perform(post("/api/runs/2026-12/" + action).header("Authorization", leila))
                .andExpect(status().isOk());
    }

    private void fixSarra() throws Exception {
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
    }

    @Test
    void openedCalculatedApprovedWithUserAndTimeInOrder() throws Exception {
        fixSarra();
        runAction("calculate");
        runAction("approve");
        events("2026-12")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].code").value("APPROVED"))
                .andExpect(jsonPath("$[0].fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$[1].code").value("CALCULATED"))
                .andExpect(jsonPath("$[1].employees").value(6))
                .andExpect(jsonPath("$[2].code").value("OPENED"))
                .andExpect(jsonPath("$[2].at").value("2026-12-21T08:00:00Z"));
    }

    @Test
    void anEditAfterCalculatingIsRecordedWithWhoMadeIt() throws Exception {
        fixSarra();
        runAction("calculate");
        fixSarra();
        runAction("calculate");
        events("2026-12")
                .andExpect(jsonPath("$[0].code").value("CALCULATED_AGAIN"))
                .andExpect(jsonPath("$[1].code").value("BACK_TO_DRAFT"))
                .andExpect(jsonPath("$[1].fullName").value("Karim Haddad"))
                .andExpect(jsonPath("$[1].change.employeeName").value("Sarra Mejri"))
                .andExpect(jsonPath("$[1].change.from").doesNotExist())
                .andExpect(jsonPath("$[2].code").value("CALCULATED"));
    }

    @Test
    void novemberTellsTheStoryOfAmirasRaise() throws Exception {
        events("2026-11")
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].code").value("APPROVED"))
                .andExpect(jsonPath("$[0].at").value("2026-11-27T09:20:00Z"))
                .andExpect(jsonPath("$[1].code").value("CALCULATED_AGAIN"))
                .andExpect(jsonPath("$[1].employees").value(6))
                .andExpect(jsonPath("$[2].code").value("BACK_TO_DRAFT"))
                .andExpect(jsonPath("$[2].fullName").value("Karim Haddad"))
                .andExpect(jsonPath("$[2].change.employeeName").value("Amira Ben Salah"))
                .andExpect(jsonPath("$[2].change.from").value("2800.000"))
                .andExpect(jsonPath("$[2].change.to").value("3000.000"))
                .andExpect(jsonPath("$[3].code").value("CALCULATED"))
                .andExpect(jsonPath("$[3].at").value("2026-11-25T15:02:00Z"))
                .andExpect(jsonPath("$[4].code").value("OPENED"));
    }

    @Test
    void unknownRunHasNoHistory() throws Exception {
        events("2026-08")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUN_NOT_FOUND"));
    }

    @Test
    void historyIsForPayrollOnly() throws Exception {
        mvc.perform(get("/api/runs/2026-11/events").header("Authorization", karim))
                .andExpect(status().isForbidden());
    }
}
