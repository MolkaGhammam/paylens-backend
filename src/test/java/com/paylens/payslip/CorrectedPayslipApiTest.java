package com.paylens.payslip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.JanuaryStory;
import com.paylens.support.PostgresTestConfig;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.hamcrest.Matchers;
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

/** US-22: Amira reads her January payslip before and after correction 1 is approved. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class CorrectedPayslipApiTest {

    private static final String C1 = "/api/runs/2027-01/corrections/1";
    private static final String REASON = "Amira's bonus agreed with her manager, secret reason";
    private static final String MINE = "/api/me/payslips/2027-01";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    private Api api;
    private String karim;
    private String leila;
    private String amira;

    @BeforeEach
    void januaryApproved() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
        amira = api.bearer("amira@medina-co.tn");
        JanuaryStory.approve(api, entities);
        api.post(
                        leila,
                        "/api/runs/2027-01/corrections",
                        Map.of("reason", REASON, "employeeIds", List.of("0042", "0017")))
                .andExpect(status().isCreated());
        entities.flush();
        api.put(karim, C1 + "/inputs/0042/BONUS", Map.of("value", "700"));
        api.put(karim, C1 + "/inputs/0017/OVERTIME", Map.of("value", "16"));
        entities.flush();
        api.post(leila, C1 + "/calculate", null).andExpect(status().isOk());
        entities.flush();
    }

    private void approveAndPayEverything() throws Exception {
        api.post(leila, C1 + "/approve", null).andExpect(status().isOk());
        entities.flush();
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "99123000331061027752"));
        entities.flush();
        api.get(leila, "/api/runs/2027-01/payment/file").andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-01/payment", Map.of("paidOn", "2027-01-31"))
                .andExpect(status().isOk());
        entities.flush();
        api.get(leila, C1 + "/payment/file").andExpect(status().isOk());
        api.post(leila, C1 + "/payment", Map.of("paidOn", "2027-02-05")).andExpect(status().isOk());
        entities.flush();
    }

    @Test
    void aCorrectionIsInvisibleUntilItIsApproved() throws Exception {
        api.get(amira, MINE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value("2447.226"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.versions.length()").value(1))
                .andExpect(jsonPath("$.correction").doesNotExist());
        api.get(amira, MINE + "?version=1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYSLIP_NOT_FOUND"));
        api.get(amira, "/api/me/payslips")
                .andExpect(jsonPath("$[?(@.period == '2027-01')].netPay").value("2447.226"))
                .andExpect(jsonPath("$[?(@.period == '2027-01')].version").value(0));
    }

    @Test
    void showsTheCorrectedVersionFirstWithWhatChanged() throws Exception {
        approveAndPayEverything();

        api.get(amira, MINE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value("2566.447"))
                .andExpect(jsonPath("$.gross").value("3700.000"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.versions[0].version").value(1))
                .andExpect(jsonPath("$.versions[1].version").value(0))
                .andExpect(jsonPath("$.previousVersion").value(0))
                .andExpect(jsonPath("$.correction.number").value(1))
                .andExpect(jsonPath("$.correction.difference").value("119.221"))
                .andExpect(jsonPath("$.correction.paidOn").value("2027-02-05"))
                .andExpect(jsonPath("$.correction.changes.length()").value(1))
                .andExpect(jsonPath("$.correction.changes[0].itemCode").value("BONUS"))
                .andExpect(jsonPath("$.correction.changes[0].from").value("500.000"))
                .andExpect(jsonPath("$.correction.changes[0].to").value("700.000"))
                .andExpect(jsonPath("$.payments.length()").value(2))
                .andExpect(jsonPath("$.payments[0].paidOn").value("2027-01-31"))
                .andExpect(jsonPath("$.payments[0].amount").value("2447.226"))
                .andExpect(jsonPath("$.payments[1].paidOn").value("2027-02-05"))
                .andExpect(jsonPath("$.payments[1].amount").value("119.221"))
                .andExpect(jsonPath("$.lines[?(@.code == 'BONUS')].amount").value("700.000"))
                .andExpect(jsonPath("$.lines[?(@.code == 'BONUS')].was").value("500.000"))
                .andExpect(jsonPath("$.lines[?(@.code == 'NET_PAY')].was").value("2447.226"))
                .andExpect(
                        jsonPath("$.lines[?(@.code == 'BASE_SALARY')].was")
                                .value(Matchers.contains(Matchers.nullValue())));
        api.get(amira, "/api/me/payslips")
                .andExpect(jsonPath("$[?(@.period == '2027-01')].netPay").value("2566.447"))
                .andExpect(jsonPath("$[?(@.period == '2027-01')].version").value(1))
                .andExpect(jsonPath("$[?(@.period == '2027-01')].correctedAt").isNotEmpty());
    }

    @Test
    void theOriginalStaysOneClickAway() throws Exception {
        approveAndPayEverything();

        api.get(amira, MINE + "?version=0")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value("2447.226"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.paidOn").value("2027-01-31"))
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.correction").doesNotExist())
                .andExpect(jsonPath("$.payments.length()").value(1))
                .andExpect(jsonPath("$.lines[?(@.code == 'BONUS')].amount").value("500.000"))
                .andExpect(jsonPath("$.comparison").doesNotExist());
        api.get(amira, MINE + "?version=7").andExpect(status().isNotFound());
    }

    @Test
    void neverShowsTheReasonToTheEmployee() throws Exception {
        approveAndPayEverything();

        for (String path : List.of(MINE, MINE + "?version=0", "/api/me/payslips")) {
            String body =
                    api.get(amira, path)
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertThat(body).doesNotContain("secret reason").doesNotContain("reason");
        }
    }

    @Test
    void anUnpaidCorrectionStillShowsWhatIsStillToBePaid() throws Exception {
        api.post(leila, C1 + "/approve", null).andExpect(status().isOk());
        entities.flush();

        api.get(amira, MINE)
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.correction.paidOn").doesNotExist())
                .andExpect(jsonPath("$.payments[1].paidOn").doesNotExist())
                .andExpect(jsonPath("$.payments[1].amount").value("119.221"));
    }

    @Test
    void hrAndPayrollReadTheLatestVersionToo() throws Exception {
        approveAndPayEverything();

        api.get(karim, "/api/employees/0042/payslips/2027-01")
                .andExpect(jsonPath("$.netPay").value("2566.447"));
        api.get(leila, "/api/employees/0042/payslips/2027-01?version=0")
                .andExpect(jsonPath("$.netPay").value("2447.226"));
    }

    @Test
    void februaryIsComparedWithJanuarysLatestVersion() throws Exception {
        api.post(leila, C1 + "/approve", null).andExpect(status().isOk());
        entities.flush();
        api.post(leila, "/api/runs", Map.of("period", "2027-02")).andExpect(status().isCreated());
        api.post(leila, "/api/runs/2027-02/calculate", null).andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-02/approve", null).andExpect(status().isOk());
        entities.flush();

        BigDecimal february =
                jdbc.queryForObject(
                        "SELECT p.net FROM payslip p JOIN payroll_run r ON r.id = p.run_id"
                                + " JOIN employee e ON e.id = p.employee_id"
                                + " WHERE r.period = '2027-02' AND e.number = '0042'",
                        BigDecimal.class);
        String expected = february.subtract(new BigDecimal("2566.447")).toPlainString();

        api.get(amira, "/api/me/payslips/2027-02")
                .andExpect(jsonPath("$.comparison.previousPeriod").value("2027-01"))
                .andExpect(jsonPath("$.comparison.difference").value(expected));
        api.get(amira, "/api/me/payslips")
                .andExpect(
                        jsonPath("$[?(@.period == '2027-02')].comparison.difference")
                                .value(expected));
    }
}
