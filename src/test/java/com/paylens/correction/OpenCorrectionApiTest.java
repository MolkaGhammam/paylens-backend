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

/** US-19: January 2027 is approved; payroll opens a correction for Amira and Youssef. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class OpenCorrectionApiTest {

    private static final String CORRECTIONS = "/api/runs/2027-01/corrections";
    private static final String REASON = "Amira's bonus and Youssef's overtime were typed wrong";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    private Api api;
    private String karim;
    private String leila;

    @BeforeEach
    void januaryApproved() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
        JanuaryStory.approve(api, entities);
    }

    private Map<String, Object> body(String reason, String... numbers) {
        return Map.of("reason", reason, "employeeIds", List.of(numbers));
    }

    private void open() throws Exception {
        api.post(leila, CORRECTIONS, body(REASON, "0042", "0017")).andExpect(status().isCreated());
        entities.flush();
    }

    @Test
    void opensCorrectionOneWithTheChosenEmployees() throws Exception {
        api.post(leila, CORRECTIONS, body(REASON, "0042", "0017"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.reason").value(REASON))
                .andExpect(jsonPath("$.ruleVersion").value("2027.1"))
                .andExpect(jsonPath("$.employees.length()").value(2))
                .andExpect(jsonPath("$.employees[0].number").value("0017"))
                .andExpect(jsonPath("$.employees[0].fullName").value("Youssef Gharbi"))
                .andExpect(jsonPath("$.employees[0].changed").value(false))
                .andExpect(jsonPath("$.employees[1].number").value("0042"))
                .andExpect(jsonPath("$.totals").doesNotExist())
                .andExpect(jsonPath("$.lines.length()").value(0));
    }

    @Test
    void copiesTheCurrentInputsOfTheChosenEmployeesOnly() throws Exception {
        open();

        assertThat(
                        jdbc.queryForList(
                                """
                                SELECT e.number || ' ' || i.item_code || ' ' || i.value
                                FROM correction_input i JOIN employee e ON e.id = i.employee_id
                                ORDER BY e.number
                                """,
                                String.class))
                .containsExactly("0017 OVERTIME 10.000", "0042 BONUS 500.000");
    }

    @Test
    void leavesTheApprovedDataExactlyAsItWas() throws Exception {
        String inputs = "SELECT string_agg(t::text, '|' ORDER BY t::text) FROM pay_input t";
        String payslips = "SELECT string_agg(t::text, '|' ORDER BY t::text) FROM payslip t";
        String lines = "SELECT string_agg(t::text, '|' ORDER BY t::text) FROM payslip_line t";
        String run =
                "SELECT t::text FROM payroll_run t WHERE period = '2027-01' AND kind = 'REGULAR'";
        List<String> before =
                List.of(
                        jdbc.queryForObject(inputs, String.class),
                        jdbc.queryForObject(payslips, String.class),
                        jdbc.queryForObject(lines, String.class),
                        jdbc.queryForObject(run, String.class));

        open();

        assertThat(
                        List.of(
                                jdbc.queryForObject(inputs, String.class),
                                jdbc.queryForObject(payslips, String.class),
                                jdbc.queryForObject(lines, String.class),
                                jdbc.queryForObject(run, String.class)))
                .isEqualTo(before);
    }

    @Test
    void readsTheCorrectionBack() throws Exception {
        open();

        api.get(leila, CORRECTIONS + "/1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.reason").value(REASON));
        api.get(leila, CORRECTIONS + "/2")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUN_NOT_FOUND"));
        api.get(leila, "/api/runs/2027-01")
                .andExpect(jsonPath("$.corrections[0].number").value(1))
                .andExpect(jsonPath("$.corrections[0].status").value("DRAFT"));
    }

    @Test
    void writesTheOpeningInTheMonthsHistory() throws Exception {
        open();

        api.get(leila, "/api/runs/2027-01/events")
                .andExpect(jsonPath("$[0].code").value("CORRECTION_OPENED"))
                .andExpect(jsonPath("$[0].correction").value(1))
                .andExpect(jsonPath("$[0].employees").value(2))
                .andExpect(jsonPath("$[0].reason").value(REASON))
                .andExpect(jsonPath("$[0].fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$[1].code").value("APPROVED"))
                .andExpect(jsonPath("$[1].correction").doesNotExist());
    }

    @Test
    void refusesWhileAnotherCorrectionIsOpen() throws Exception {
        open();

        api.post(leila, CORRECTIONS, body(REASON, "0042"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_ALREADY_OPEN"));
    }

    @Test
    void refusesAMonthThatIsNotApproved() throws Exception {
        api.post(leila, "/api/runs", Map.of("period", "2027-02")).andExpect(status().isCreated());
        entities.flush();

        api.post(leila, "/api/runs/2027-02/corrections", body(REASON, "0042"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_APPROVED"));
        api.post(leila, "/api/runs/2027-03/corrections", body(REASON, "0042"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUN_NOT_FOUND"));
    }

    @Test
    void needsAReasonOfThreeToTwoHundredCharacters() throws Exception {
        for (String reason : List.of("", "  ab  ", "x".repeat(201))) {
            api.post(leila, CORRECTIONS, body(reason, "0042"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CORRECTION_REASON_REQUIRED"));
        }
        api.post(leila, CORRECTIONS, body("x".repeat(200), "0042")).andExpect(status().isCreated());
    }

    @Test
    void needsEmployeesWithAPayslipThatMonth() throws Exception {
        api.post(leila, CORRECTIONS, body(REASON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CORRECTION_EMPLOYEES_REQUIRED"));
        api.post(leila, CORRECTIONS, body(REASON, "9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
        // Hired after January: no payslip that month.
        jdbc.update("UPDATE employee SET hire_date = '2027-02-01' WHERE number = '0061'");
        jdbc.update(
                "DELETE FROM payslip_line WHERE payslip_id IN"
                        + " (SELECT id FROM payslip WHERE employee_id ="
                        + " (SELECT id FROM employee WHERE number = '0061'))");
        jdbc.update(
                "DELETE FROM payslip WHERE employee_id = (SELECT id FROM employee WHERE number = '0061')");
        api.post(leila, CORRECTIONS, body(REASON, "0061"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_IN_RUN"));
    }

    @Test
    void isForPayrollOnly() throws Exception {
        api.post(karim, CORRECTIONS, body(REASON, "0042")).andExpect(status().isForbidden());
        String amira = api.bearer("amira@medina-co.tn");
        api.post(amira, CORRECTIONS, body(REASON, "0042")).andExpect(status().isForbidden());
    }
}
