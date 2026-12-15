package com.paylens.employee;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.PostgresTestConfig;
import com.paylens.support.SignIn;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Every test rolls back, so the seeded story stays as it is for the next one. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class EmployeeApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    private String karim;

    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void signInWithNovemberApproved() throws Exception {
        karim = SignIn.bearer(mvc, json, "karim@medina-co.tn");
        jdbc.update(
                """
                INSERT INTO payroll_run (period, status, opened_by, opened_at, approved_by, approved_at)
                SELECT '2026-11', 'APPROVED', id, now(), id, now() FROM app_user
                WHERE username = 'leila@medina-co.tn'""");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return mvc.perform(
                request.header("Authorization", karim)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)));
    }

    private Map<String, Object> newEmployee(String gross) {
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Ines Bouzid");
        body.put("number", "0062");
        body.put("hireDate", "2027-01-01");
        body.put("familySituation", "SINGLE");
        body.put("children", 0);
        body.put("monthlyGross", gross);
        return body;
    }

    private Map<String, Object> sarraWithFamily(String hireDate) {
        return Map.of(
                "fullName",
                "Sarra Mejri",
                "hireDate",
                hireDate,
                "familySituation",
                "SINGLE",
                "children",
                0);
    }

    @Test
    void listsTheSevenStoryEmployeesByNumber() throws Exception {
        mvc.perform(get("/api/employees").header("Authorization", karim))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[0].number").value("0008"))
                .andExpect(jsonPath("$[6].fullName").value("Mehdi Karoui"))
                .andExpect(jsonPath("$[6].hireDate").value("2027-01-01"));
    }

    @Test
    void sarraHasNoFamilyAndADecemberRaise() throws Exception {
        mvc.perform(get("/api/employees/0031").header("Authorization", karim))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familySituation").isEmpty())
                .andExpect(jsonPath("$.children").isEmpty())
                .andExpect(jsonPath("$.salary.gross").value("1850.000"))
                .andExpect(jsonPath("$.salary.since").value("2026-12-01"))
                .andExpect(jsonPath("$.salary.previousGross").value("1700.000"));
    }

    @Test
    void unknownEmployeeIsNotFound() throws Exception {
        mvc.perform(get("/api/employees/9999").header("Authorization", karim))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void hrAddsAnEmployeeWithTheFirstSalaryFromTheHireDate() throws Exception {
        send(post("/api/employees"), newEmployee("2700.5"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.salary.gross").value("2700.500"))
                .andExpect(jsonPath("$.salary.since").value("2027-01-01"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.000", "-100", "2700.1234", "abc", ""})
    void grossMustBeAboveZeroWithAtMostThreeDecimals(String gross) throws Exception {
        send(post("/api/employees"), newEmployee(gross))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GROSS_INVALID"));
    }

    @Test
    void employeeNumberMustBeUnique() throws Exception {
        Map<String, Object> body = newEmployee("2700.000");
        body.put("number", "0042");
        send(post("/api/employees"), body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NUMBER_TAKEN"));
    }

    @Test
    void hrFillsInSarrasFamilyAfterNovemberIsApproved() throws Exception {
        send(put("/api/employees/0031"), sarraWithFamily("2025-06-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familySituation").value("SINGLE"))
                .andExpect(jsonPath("$.children").value(0));
    }

    @Test
    void hireDateCannotMoveInsideAnApprovedPeriod() throws Exception {
        send(put("/api/employees/0031"), sarraWithFamily("2025-07-01"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERIOD_LOCKED"));
    }

    @Test
    void newEmployeeCannotStartInAnApprovedPeriod() throws Exception {
        Map<String, Object> body = newEmployee("2700.000");
        body.put("hireDate", "2026-11-10");
        send(post("/api/employees"), body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERIOD_LOCKED"));
    }

    @Test
    void newSalaryStartsAfterTheApprovedPeriod() throws Exception {
        send(post("/api/employees/0042/salaries"), Map.of("monthlyGross", "3100.000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salary.gross").value("3100.000"))
                .andExpect(jsonPath("$.salary.since").value("2026-12-01"))
                .andExpect(jsonPath("$.salary.previousGross").value("3000.000"));
    }

    @Test
    void secondSalaryChangeInTheOpenMonthReplacesTheFirst() throws Exception {
        send(post("/api/employees/0031/salaries"), Map.of("monthlyGross", "1900.000"))
                .andExpect(jsonPath("$.salary.gross").value("1900.000"))
                .andExpect(jsonPath("$.salary.since").value("2026-12-01"))
                .andExpect(jsonPath("$.salary.previousGross").value("1700.000"));
    }

    @Test
    void newSalaryNeverStartsBeforeTheHireDate() throws Exception {
        send(post("/api/employees/0061/salaries"), Map.of("monthlyGross", "2800.000"))
                .andExpect(jsonPath("$.salary.since").value("2027-01-01"))
                .andExpect(jsonPath("$.salary.previousGross").isEmpty());
    }

    @Test
    void payrollAdminCannotEditEmployees() throws Exception {
        String leila = SignIn.bearer(mvc, json, "leila@medina-co.tn");
        mvc.perform(get("/api/employees").header("Authorization", leila))
                .andExpect(status().isForbidden());
    }
}
