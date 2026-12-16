package com.paylens.inputs;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.PostgresTestConfig;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** US-12. October and November 2026 are approved; December is open in the seeded story. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class InputsApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private Api api;
    private String karim;
    private String leila;

    @BeforeEach
    void signIn() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
    }

    private ResultActions put(String period, String number, String item, String value)
            throws Exception {
        String path = "/api/periods/%s/inputs/%s/%s".formatted(period, number, item);
        return api.put(karim, path, Map.of("value", value));
    }

    @Test
    void theOpenPeriodIsTheFirstMonthNotApproved() throws Exception {
        api.get(karim, "/api/periods/open").andExpect(jsonPath("$.period").value("2026-12"));
    }

    @Test
    void listsTheFiveItems() throws Exception {
        api.get(leila, "/api/pay-items")
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[1].code").value("OVERTIME"))
                .andExpect(jsonPath("$[1].unit").value("HOURS"));
    }

    @Test
    void januaryListsEveryoneEmployedWithJoinAndLeaveDates() throws Exception {
        api.put(karim, "/api/employees/0023/end-date", Map.of("endDate", "2027-01-15"));
        api.get(leila, "/api/periods/2027-01/inputs")
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.employees.length()").value(7))
                .andExpect(jsonPath("$.employees[2].leavesOn").value("2027-01-15"))
                .andExpect(jsonPath("$.employees[6].joinedOn").value("2027-01-01"));
    }

    @Test
    void entersChangesAndRemovesAnInput() throws Exception {
        put("2027-01", "0042", "BONUS", "500")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees[4].inputs[0].itemCode").value("BONUS"))
                .andExpect(jsonPath("$.employees[4].inputs[0].value").value("500.000"));
        put("2027-01", "0042", "BONUS", "650.5")
                .andExpect(jsonPath("$.employees[4].inputs.length()").value(1))
                .andExpect(jsonPath("$.employees[4].inputs[0].value").value("650.500"));
        put("2027-01", "0017", "OVERTIME", "10")
                .andExpect(jsonPath("$.employees[1].inputs[0].value").value("10.00"));
        api.delete(karim, "/api/periods/2027-01/inputs/0042/BONUS")
                .andExpect(jsonPath("$.employees[4].inputs.length()").value(0));
    }

    @ParameterizedTest
    @CsvSource({
        "BONUS,0",
        "BONUS,-5",
        "BONUS,1.2345",
        "OVERTIME,10.123",
        "UNPAID_ABSENCE,27",
        "BONUS,abc"
    })
    void refusesAnInvalidValue(String item, String value) throws Exception {
        put("2027-01", "0042", item, value)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INPUT_VALUE_INVALID"));
    }

    @Test
    void refusesSomeoneNotEmployedThatMonth() throws Exception {
        put("2026-12", "0061", "BONUS", "100")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_ACTIVE"));
    }

    @Test
    void refusesEveryChangeAfterApproval() throws Exception {
        put("2026-11", "0042", "BONUS", "100")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INPUT_PERIOD_LOCKED"));
        api.get(leila, "/api/periods/2026-11/inputs").andExpect(jsonPath("$.locked").value(true));
    }

    @Test
    void aChangeSendsACalculatedRunBackToDraft() throws Exception {
        api.put(
                karim,
                "/api/employees/0031",
                Map.of(
                        "fullName", "Sarra Mejri",
                        "hireDate", "2025-06-15",
                        "familySituation", "SINGLE",
                        "children", 0));
        api.post(leila, "/api/runs/2026-12/calculate", null).andExpect(status().isOk());
        put("2026-12", "0042", "BONUS", "100").andExpect(status().isOk());
        api.get(leila, "/api/runs/2026-12").andExpect(jsonPath("$.status").value("DRAFT"));
        api.get(leila, "/api/runs/2026-12/events")
                .andExpect(jsonPath("$[0].code").value("INPUTS_CHANGED"))
                .andExpect(jsonPath("$[0].change.employeeName").value("Amira Ben Salah"))
                .andExpect(jsonPath("$[0].change.item").value("BONUS"));
    }

    @Test
    void onlyHrEntersInputs() throws Exception {
        api.put(leila, "/api/periods/2027-01/inputs/0042/BONUS", Map.of("value", "100"))
                .andExpect(status().isForbidden());
        api.get(api.bearer("amira@medina-co.tn"), "/api/periods/2027-01/inputs")
                .andExpect(status().isForbidden());
    }
}
