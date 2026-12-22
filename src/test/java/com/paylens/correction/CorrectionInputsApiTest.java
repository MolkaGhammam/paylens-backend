package com.paylens.correction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.JanuaryStory;
import com.paylens.support.PostgresTestConfig;
import jakarta.persistence.EntityManager;
import java.util.List;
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

/** US-20: HR changes the inputs of Amira and Youssef in correction 1 of January 2027. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class CorrectionInputsApiTest {

    private static final String INPUTS = "/api/runs/2027-01/corrections/1/inputs";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    private Api api;
    private String karim;
    private String leila;

    @BeforeEach
    void correctionOpen() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
        JanuaryStory.approve(api, entities);
        api.post(
                        leila,
                        "/api/runs/2027-01/corrections",
                        Map.of(
                                "reason",
                                "Bonus and overtime typed wrong",
                                "employeeIds",
                                List.of("0042", "0017")))
                .andExpect(status().isCreated());
        entities.flush();
    }

    private void bonus(String value) throws Exception {
        api.put(karim, INPUTS + "/0042/BONUS", Map.of("value", value)).andExpect(status().isOk());
        entities.flush();
    }

    @Test
    void listsTheCopiedInputsNextToTheApprovedOnes() throws Exception {
        api.get(karim, "/api/periods/2027-01/inputs")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(true))
                .andExpect(jsonPath("$.correction.number").value(1))
                .andExpect(jsonPath("$.correction.status").value("DRAFT"))
                .andExpect(jsonPath("$.correction.reason").value("Bonus and overtime typed wrong"))
                .andExpect(jsonPath("$.correction.employees.length()").value(2))
                .andExpect(jsonPath("$.correction.employees[0].number").value("0017"))
                .andExpect(
                        jsonPath("$.correction.employees[0].inputs[0].itemCode").value("OVERTIME"))
                .andExpect(jsonPath("$.correction.employees[0].inputs[0].value").value("10.00"))
                .andExpect(jsonPath("$.correction.employees[0].inputs[0].was").value("10.00"))
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].value").value("500.000"))
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].was").value("500.000"));
    }

    @Test
    void changesTheValueAndKeepsWhatItWas() throws Exception {
        api.put(karim, INPUTS + "/0042/BONUS", Map.of("value", "700"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].value").value("700.000"))
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].was").value("500.000"));
        api.put(karim, INPUTS + "/0017/OVERTIME", Map.of("value", "16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correction.employees[0].inputs[0].value").value("16.00"));
        entities.flush();

        api.get(leila, "/api/runs/2027-01/corrections/1")
                .andExpect(jsonPath("$.employees[0].changed").value(true))
                .andExpect(jsonPath("$.employees[1].changed").value(true));
        // The approved inputs are untouched.
        assertThat(
                        jdbc.queryForList(
                                "SELECT value::text FROM pay_input WHERE period = '2027-01'"
                                        + " AND item_code = 'BONUS'",
                                String.class))
                .containsExactly("500.000");
    }

    @Test
    void anInputChangedBackIsNotAChange() throws Exception {
        bonus("700");
        bonus("500");

        api.get(leila, "/api/runs/2027-01/corrections/1")
                .andExpect(jsonPath("$.employees[1].changed").value(false));
    }

    @Test
    void removesAnInput() throws Exception {
        api.delete(karim, INPUTS + "/0042/BONUS")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].value").doesNotExist())
                .andExpect(jsonPath("$.correction.employees[1].inputs[0].was").value("500.000"));
        entities.flush();

        api.get(leila, "/api/runs/2027-01/corrections/1")
                .andExpect(jsonPath("$.employees[1].changed").value(true));
    }

    @Test
    void writesEachChangeInTheHistory() throws Exception {
        bonus("700");
        bonus("700");

        api.get(leila, "/api/runs/2027-01/events")
                .andExpect(jsonPath("$[0].code").value("CORRECTION_INPUTS_CHANGED"))
                .andExpect(jsonPath("$[0].correction").value(1))
                .andExpect(jsonPath("$[0].fullName").value("Karim Haddad"))
                .andExpect(jsonPath("$[0].change.employeeName").value("Amira Ben Salah"))
                .andExpect(jsonPath("$[0].change.item").value("BONUS"))
                .andExpect(jsonPath("$[0].change.from").value("500.000"))
                .andExpect(jsonPath("$[0].change.to").value("700.000"))
                .andExpect(jsonPath("$[1].code").value("CORRECTION_OPENED"));
    }

    @Test
    void onlyTheCorrectionsEmployeesCanBeChanged() throws Exception {
        api.put(karim, INPUTS + "/0031/BONUS", Map.of("value", "100"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_IN_CORRECTION"));
        api.delete(karim, INPUTS + "/0031/UNPAID_ABSENCE")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_IN_CORRECTION"));
        api.put(karim, INPUTS + "/9999/BONUS", Map.of("value", "100"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void followsThePhaseTwoValueRules() throws Exception {
        for (String bad : List.of("0", "-5", "abc", "12.3456", "")) {
            api.put(karim, INPUTS + "/0042/BONUS", Map.of("value", bad))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INPUT_VALUE_INVALID"));
        }
        api.put(karim, INPUTS + "/0042/UNPAID_ABSENCE", Map.of("value", "27"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INPUT_VALUE_INVALID"));
        api.put(karim, INPUTS + "/0042/NOPE", Map.of("value", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAY_ITEM_NOT_FOUND"));
    }

    @Test
    void theRegularJanuaryInputsStayLocked() throws Exception {
        api.put(karim, "/api/periods/2027-01/inputs/0042/BONUS", Map.of("value", "700"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INPUT_PERIOD_LOCKED"));
    }

    @Test
    void sendsACalculatedCorrectionBackToDraft() throws Exception {
        jdbc.update("UPDATE payroll_run SET status = 'CALCULATED' WHERE correction_no = 1");
        entities.clear();

        bonus("700");

        api.get(leila, "/api/runs/2027-01/corrections/1")
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void refusesEveryChangeOnceApproved() throws Exception {
        jdbc.update(
                "UPDATE payroll_run SET status = 'APPROVED', approved_at = now(),"
                        + " approved_by = opened_by WHERE correction_no = 1");
        entities.clear();

        api.put(karim, INPUTS + "/0042/BONUS", Map.of("value", "700"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_LOCKED"));
        api.delete(karim, INPUTS + "/0042/BONUS")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_LOCKED"));
    }

    @Test
    void isForHrOnly() throws Exception {
        api.put(leila, INPUTS + "/0042/BONUS", Map.of("value", "700"))
                .andExpect(status().isForbidden());
        api.delete(leila, INPUTS + "/0042/BONUS").andExpect(status().isForbidden());
        api.put(api.bearer("amira@medina-co.tn"), INPUTS + "/0042/BONUS", Map.of("value", "700"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownCorrectionIsNotFound() throws Exception {
        api.put(karim, "/api/runs/2027-01/corrections/2/inputs/0042/BONUS", Map.of("value", "7"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUN_NOT_FOUND"));
    }
}
