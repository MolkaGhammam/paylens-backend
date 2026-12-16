package com.paylens.employee;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.PostgresTestConfig;
import java.util.HashMap;
import java.util.Map;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** US-10 and US-11. October and November 2026 are approved in the seeded story. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class LeaversAndRaisesApiTest {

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

    private static Map<String, Object> endDate(String day) {
        Map<String, Object> body = new HashMap<>();
        body.put("endDate", day);
        return body;
    }

    private void calculateJanuary() throws Exception {
        api.put(
                        karim,
                        "/api/employees/0031",
                        Map.of(
                                "fullName", "Sarra Mejri",
                                "hireDate", "2025-06-15",
                                "familySituation", "SINGLE",
                                "children", 0))
                .andExpect(status().isOk());
        api.post(leila, "/api/runs", Map.of("period", "2027-01")).andExpect(status().isCreated());
        api.post(leila, "/api/runs/2027-01/calculate", null).andExpect(status().isOk());
    }

    @Test
    void walidLeavesOnThe15th() throws Exception {
        api.put(karim, "/api/employees/0023/end-date", endDate("2027-01-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endDate").value("2027-01-15"));
        calculateJanuary();
        api.get(leila, "/api/employees/0023/payslips/2027-01")
                .andExpect(jsonPath("$.gross").value("1161.290"))
                .andExpect(jsonPath("$.lines[0].inputs.daysInMonth").value(31))
                .andExpect(jsonPath("$.lines[0].inputs.segments[0].days").value(15));
    }

    @Test
    void walidIsNotInFebruary() throws Exception {
        api.put(karim, "/api/employees/0023/end-date", endDate("2027-01-15"));
        api.post(leila, "/api/runs", Map.of("period", "2027-02"))
                .andExpect(status().isCreated())
                .andExpect(
                        jsonPath("$.employees[*].number", Matchers.not(Matchers.hasItem("0023"))));
    }

    @Test
    void leavingBeforeHireIsRefused() throws Exception {
        api.put(karim, "/api/employees/0023/end-date", endDate("2020-01-01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("END_DATE_BEFORE_HIRE"));
    }

    @Test
    void leavingInsideAnApprovedMonthIsRefused() throws Exception {
        api.put(karim, "/api/employees/0023/end-date", endDate("2026-11-20"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("END_DATE_IN_LOCKED_PERIOD"));
    }

    @Test
    void aRaiseOnThe16thSplitsJanuary() throws Exception {
        api.post(
                        karim,
                        "/api/employees/0017/salaries",
                        Map.of("monthlyGross", "3300.000", "validFrom", "2027-01-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salaries[0].gross").value("3300.000"))
                .andExpect(jsonPath("$.salaries[0].from").value("2027-01-16"))
                .andExpect(jsonPath("$.salaries[1].gross").value("3000.000"));
        calculateJanuary();
        api.get(leila, "/api/employees/0017/payslips/2027-01")
                .andExpect(jsonPath("$.gross").value("3154.839"))
                .andExpect(jsonPath("$.netPay").value("2241.471"))
                .andExpect(jsonPath("$.lines[0].inputs.segments.length()").value(2));
    }

    @Test
    void aSalaryInsideAnApprovedMonthIsRefused() throws Exception {
        api.post(
                        karim,
                        "/api/employees/0017/salaries",
                        Map.of("monthlyGross", "3300.000", "validFrom", "2026-11-16"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SALARY_IN_LOCKED_PERIOD"));
    }

    @Test
    void onlyHrSetsALeavingDate() throws Exception {
        api.put(leila, "/api/employees/0023/end-date", endDate("2027-01-15"))
                .andExpect(status().isForbidden());
    }
}
