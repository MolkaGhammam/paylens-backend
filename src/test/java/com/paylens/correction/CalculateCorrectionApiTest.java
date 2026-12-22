package com.paylens.correction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.JanuaryStory;
import com.paylens.support.PostgresTestConfig;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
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

/** US-21: calculate, approve and pay corrections of January 2027, against the reference table. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class CalculateCorrectionApiTest {

    private static final String C1 = "/api/runs/2027-01/corrections/1";
    private static final String C2 = "/api/runs/2027-01/corrections/2";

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

    private void open(String... numbers) throws Exception {
        api.post(
                        leila,
                        "/api/runs/2027-01/corrections",
                        Map.of("reason", "Typed wrong", "employeeIds", List.of(numbers)))
                .andExpect(status().isCreated());
        entities.flush();
    }

    private void set(String base, String number, String item, String value) throws Exception {
        api.put(karim, base + "/inputs/%s/%s".formatted(number, item), Map.of("value", value))
                .andExpect(status().isOk());
        entities.flush();
    }

    private void calculate(String base) throws Exception {
        api.post(leila, base + "/calculate", null).andExpect(status().isOk());
        entities.flush();
    }

    private void approve(String base) throws Exception {
        api.post(leila, base + "/approve", null).andExpect(status().isOk());
        entities.flush();
    }

    private void correctionOne() throws Exception {
        open("0042", "0017");
        set(C1, "0042", "BONUS", "700");
        set(C1, "0017", "OVERTIME", "16");
    }

    private String net(int version, String number) {
        return jdbc.queryForObject(
                "SELECT p.net::text FROM payslip p JOIN employee e ON e.id = p.employee_id"
                        + " WHERE p.version = ? AND e.number = ?",
                String.class,
                version,
                number);
    }

    @Test
    void correctionOneGivesTheReferenceDifferences() throws Exception {
        correctionOne();

        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.totals.net").value("209.498"))
                .andExpect(jsonPath("$.totals.employerCost").value("411.434"))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].number").value("0017"))
                .andExpect(jsonPath("$.lines[0].difference").value("90.277"))
                .andExpect(jsonPath("$.lines[0].changes[0].itemCode").value("OVERTIME"))
                .andExpect(jsonPath("$.lines[0].changes[0].from").value("10.00"))
                .andExpect(jsonPath("$.lines[0].changes[0].to").value("16.00"))
                .andExpect(jsonPath("$.lines[1].number").value("0042"))
                .andExpect(jsonPath("$.lines[1].difference").value("119.221"))
                .andExpect(jsonPath("$.lines[1].changes[0].from").value("500.000"))
                .andExpect(jsonPath("$.lines[1].changes[0].to").value("700.000"))
                .andExpect(jsonPath("$.periodNet").doesNotExist());
        entities.flush();

        assertThat(net(1, "0042")).isEqualTo("2566.447");
        assertThat(net(1, "0017")).isEqualTo("2389.907");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT p.gross::text || ' ' || l.amount::text FROM payslip p"
                                        + " JOIN payslip_line l ON l.payslip_id = p.id"
                                        + " JOIN employee e ON e.id = p.employee_id"
                                        + " WHERE p.version = 1 AND e.number = '0042' AND l.code = 'IRPP'",
                                String.class))
                .isEqualTo("3700.000 743.641");
    }

    @Test
    void theOriginalRunStaysAsItWasAndTheMonthAddsUpToTheLatestVersions() throws Exception {
        String original =
                jdbc.queryForObject(
                        "SELECT string_agg(p::text, '|' ORDER BY p.id) FROM payslip p WHERE version = 0",
                        String.class);
        correctionOne();
        calculate(C1);

        api.post(leila, C1 + "/approve", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approval.fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$.periodNet").value("12969.696"));
        entities.flush();

        api.get(leila, "/api/runs/2027-01")
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.totals.net").value("12760.198"))
                .andExpect(jsonPath("$.totals.employerCost").value("21039.101"))
                .andExpect(jsonPath("$.corrections[0].number").value(1))
                .andExpect(jsonPath("$.corrections[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.corrections[0].difference").value("209.498"))
                .andExpect(jsonPath("$.corrections[0].items[0]").value("BONUS"))
                .andExpect(jsonPath("$.corrections[0].items[1]").value("OVERTIME"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT string_agg(p::text, '|' ORDER BY p.id) FROM payslip p"
                                        + " WHERE version = 0",
                                String.class))
                .isEqualTo(original);
        assertThat(
                        jdbc.queryForObject(
                                """
                                SELECT sum(employer_cost)::text FROM (
                                    SELECT DISTINCT ON (p.employee_id) p.employer_cost
                                    FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                                    WHERE r.period = '2027-01'
                                    ORDER BY p.employee_id, p.version DESC) latest
                                """,
                                String.class))
                .isEqualTo("21450.535");
    }

    @Test
    void theRunsListShowsTheCorrectionUnderItsMonth() throws Exception {
        correctionOne();
        calculate(C1);

        api.get(leila, "/api/runs")
                .andExpect(jsonPath("$[?(@.period == '2027-01')].corrections[0].number").value(1))
                .andExpect(
                        jsonPath("$[?(@.period == '2027-01')].corrections[0].status")
                                .value("CALCULATED"))
                .andExpect(
                        jsonPath("$[?(@.period == '2027-01')].corrections[0].difference")
                                .value("209.498"))
                .andExpect(jsonPath("$[?(@.period == '2027-01')].totalNet").value("12760.198"));
    }

    @Test
    void aNegativeDifferenceIsToRecoverAndNotInTheBankFile() throws Exception {
        open("0031");
        set(C1, "0031", "UNPAID_ABSENCE", "3");

        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.net").value("-49.227"))
                .andExpect(jsonPath("$.totals.employerCost").value("-83.300"))
                .andExpect(jsonPath("$.lines[0].difference").value("-49.227"));
        entities.flush();
        approve(C1);

        String file =
                api.get(leila, C1 + "/payment/file")
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        assertThat(file)
                .isEqualTo("H;PAYLENS;2027-01;C1;99123000710042026049;0;0.000\r\nT;0;0.000\r\n");
    }

    @Test
    void correctionTwoComparesWithCorrectionOne() throws Exception {
        correctionOne();
        calculate(C1);
        approve(C1);

        open("0017");
        api.get(karim, "/api/periods/2027-01/inputs")
                .andExpect(jsonPath("$.correction.number").value(2))
                .andExpect(jsonPath("$.correction.employees[0].inputs[0].was").value("16.00"));
        set(C2, "0017", "OVERTIME", "20");

        api.post(leila, C2 + "/calculate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.net").value("60.185"))
                .andExpect(jsonPath("$.totals.employerCost").value("118.196"))
                .andExpect(jsonPath("$.lines[0].changes[0].from").value("16.00"))
                .andExpect(jsonPath("$.lines[0].changes[0].to").value("20.00"));
        entities.flush();
        assertThat(net(2, "0017")).isEqualTo("2450.092");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT p.version FROM payslip p WHERE p.id = (SELECT replaces_payslip_id"
                                        + " FROM payslip WHERE version = 2)",
                                Integer.class))
                .isEqualTo(1);
    }

    @Test
    void refusesACorrectionThatChangesNothing() throws Exception {
        open("0017");
        set(C1, "0017", "OVERTIME", "10");

        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_NO_CHANGE"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payslip WHERE version = 1", Integer.class))
                .isZero();
    }

    @Test
    void refusesANegativeNetAndSavesNothing() throws Exception {
        open("0055");
        set(C1, "0055", "SALARY_ADVANCE", "1000");

        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NEGATIVE_NET"))
                .andExpect(jsonPath("$.employees[0].number").value("0055"));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payslip WHERE version = 1", Integer.class))
                .isZero();
    }

    @Test
    void changingAnInputAfterCalculatingStartsAgain() throws Exception {
        correctionOne();
        calculate(C1);

        set(C1, "0042", "BONUS", "800");

        api.get(leila, C1)
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.totals").doesNotExist());
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payslip WHERE version = 1", Integer.class))
                .isZero();
        calculate(C1);
        api.get(leila, C1).andExpect(jsonPath("$.lines[1].difference").value("178.833"));
    }

    @Test
    void approvalNeedsACalculationAndEndsEveryChange() throws Exception {
        correctionOne();

        api.post(leila, C1 + "/approve", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_CALCULATED"));
        calculate(C1);
        approve(C1);
        api.post(leila, C1 + "/approve", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_LOCKED"));
        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CORRECTION_LOCKED"));
    }

    @Test
    void paysOnlyTheDifferencesOfCorrectionOne() throws Exception {
        correctionOne();
        calculate(C1);
        approve(C1);

        api.get(leila, C1 + "/payment")
                .andExpect(jsonPath("$.transfers").value(2))
                .andExpect(jsonPath("$.total").value("209.498"))
                .andExpect(jsonPath("$.paidOn").doesNotExist());
        api.post(leila, C1 + "/payment", Map.of("paidOn", "2027-02-05"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_FILE_REQUIRED"));

        String file =
                api.get(leila, C1 + "/payment/file")
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        assertThat(file)
                .isEqualTo(
                        """
                        H;PAYLENS;2027-01;C1;99123000710042026049;2;209.498\r
                        D;0017;YOUSSEF GHARBI;99045000263017072495;90.277;RAPPEL SALAIRE 2027-01 C1\r
                        D;0042;AMIRA BEN SALAH;99045000421337004260;119.221;RAPPEL SALAIRE 2027-01 C1\r
                        T;2;209.498\r
                        """);

        api.post(leila, C1 + "/payment", Map.of("paidOn", "2027-02-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidOn").value("2027-02-05"));
        entities.flush();
        api.get(leila, C1)
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidOn").value("2027-02-05"));
        api.post(leila, C1 + "/payment", Map.of("paidOn", "2027-02-05"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_ALREADY_PAID"));
        // January's own payment is a different run: still not paid.
        api.get(leila, "/api/runs/2027-01/payment").andExpect(jsonPath("$.paidOn").doesNotExist());
    }

    @Test
    void theHistoryHoldsEveryStepOfTheCorrection() throws Exception {
        correctionOne();
        calculate(C1);
        approve(C1);
        api.get(leila, C1 + "/payment/file").andExpect(status().isOk());
        api.post(leila, C1 + "/payment", Map.of("paidOn", "2027-02-05")).andExpect(status().isOk());

        api.get(leila, "/api/runs/2027-01/events")
                .andExpect(jsonPath("$[0].code").value("PAID"))
                .andExpect(jsonPath("$[0].correction").value(1))
                .andExpect(jsonPath("$[1].code").value("PAYMENT_FILE_CREATED"))
                .andExpect(jsonPath("$[1].payment.transfers").value(2))
                .andExpect(jsonPath("$[1].payment.total").value("209.498"))
                .andExpect(jsonPath("$[2].code").value("APPROVED"))
                .andExpect(jsonPath("$[2].correction").value(1))
                .andExpect(jsonPath("$[3].code").value("CALCULATED"))
                .andExpect(jsonPath("$[3].employees").value(2))
                .andExpect(jsonPath("$[3].correction").value(1));
    }

    @Test
    void usesTheFamilyOfThatMonthNotToday() throws Exception {
        // Mehdi is single on his January payslip; HR makes him head of household later.
        jdbc.update(
                "UPDATE employee SET marital_status = 'MARRIED', head_of_household = true,"
                        + " children = 2 WHERE number = '0061'");
        open("0061");
        set(C1, "0061", "BONUS", "100");

        api.post(leila, C1 + "/calculate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].number").value("0061"));
        entities.flush();

        assertThat(
                        jdbc.queryForObject(
                                "SELECT marital_status || ' ' || children FROM payslip WHERE version = 1",
                                String.class))
                .isEqualTo("SINGLE 0");
    }

    @Test
    void anotherRoleCannotCalculateOrApprove() throws Exception {
        correctionOne();

        api.post(karim, C1 + "/calculate", null).andExpect(status().isForbidden());
        api.post(karim, C1 + "/approve", null).andExpect(status().isForbidden());
        api.post(leila, "/api/runs/2027-01/corrections/9/calculate", null)
                .andExpect(status().isNotFound());
    }
}
