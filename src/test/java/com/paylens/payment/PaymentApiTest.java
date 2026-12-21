package com.paylens.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.Api;
import com.paylens.support.JanuaryStory;
import com.paylens.support.PostgresTestConfig;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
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

/** US-18: January 2027 approved, its bank file, then its payment. Today is 5 February 2027. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class PaymentApiTest {

    private static final String JANUARY = "/api/runs/2027-01/payment";
    private static final String MEHDI_RIB = "99123000331061027752";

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

    private void giveMehdiHisRib() throws Exception {
        changeRib("0061");
    }

    private void changeRib(String number) throws Exception {
        api.put(karim, "/api/employees/%s/bank-account".formatted(number), Map.of("rib", MEHDI_RIB))
                .andExpect(status().isOk());
        entities.flush();
    }

    private String writeFile() throws Exception {
        return api.get(leila, JANUARY + "/file")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    void writesJanuarysBankFileByteForByte() throws Exception {
        giveMehdiHisRib();

        byte[] file =
                api.get(leila, JANUARY + "/file")
                        .andExpect(status().isOk())
                        .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                        .andExpect(
                                header().string(
                                                "Content-Disposition",
                                                "attachment; filename=\"paylens-2027-01-transfers.csv\""))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray();

        assertThat(new String(file, StandardCharsets.UTF_8))
                .isEqualTo(
                        """
                        H;PAYLENS;2027-01;R;99123000710042026049;7;12760.198\r
                        D;0008;HICHEM JAZIRI;99123000412008015856;3556.950;SALAIRE 2027-01\r
                        D;0017;YOUSSEF GHARBI;99045000263017072495;2299.630;SALAIRE 2027-01\r
                        D;0023;WALID CHAABANE;99210000884023039138;757.939;SALAIRE 2027-01\r
                        D;0031;SARRA MEJRI;99123000557031086644;1328.518;SALAIRE 2027-01\r
                        D;0042;AMIRA BEN SALAH;99045000421337004260;2447.226;SALAIRE 2027-01\r
                        D;0055;NOUR AYARI;99210000119055061374;406.440;SALAIRE 2027-01\r
                        D;0061;MEHDI KAROUI;99123000331061027752;1963.495;SALAIRE 2027-01\r
                        T;7;12760.198\r
                        """);
        assertThat(file[0]).as("no byte order mark").isEqualTo((byte) 'H');
    }

    @Test
    void refusesTheFileWhileMehdiHasNoRib() throws Exception {
        api.get(leila, JANUARY + "/file")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("RIB_MISSING"))
                .andExpect(jsonPath("$.employees[0].number").value("0061"))
                .andExpect(jsonPath("$.employees[0].fullName").value("Mehdi Karoui"))
                .andExpect(jsonPath("$.employees.length()").value(1));

        assertThat(transferCount()).isZero();
    }

    @Test
    void showsWhatIsDueBeforeTheFile() throws Exception {
        api.get(leila, JANUARY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transfers").value(7))
                .andExpect(jsonPath("$.total").value("12760.198"))
                .andExpect(jsonPath("$.company.name").value("Medina Co. SARL"))
                .andExpect(jsonPath("$.company.rib").value("99123000710042026049"))
                .andExpect(jsonPath("$.missing[0].fullName").value("Mehdi Karoui"))
                .andExpect(jsonPath("$.file").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.today").value("2027-02-05"))
                .andExpect(jsonPath("$.paidOn").value(Matchers.nullValue()));
    }

    @Test
    void payrollNeverReadsAnEmployeesRib() throws Exception {
        giveMehdiHisRib();
        writeFile();

        String view = api.get(leila, JANUARY).andReturn().getResponse().getContentAsString();
        assertThat(view).doesNotContain("99045000421337004260").doesNotContain(MEHDI_RIB);
        api.get(leila, "/api/employees/0042").andExpect(status().isForbidden());
    }

    @Test
    void refusesToPayWithoutAFile() throws Exception {
        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-31"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_FILE_REQUIRED"));
    }

    @Test
    void refusesADateBeforeTheApprovalOrAfterToday() throws Exception {
        giveMehdiHisRib();
        writeFile();
        String approvedOn =
                json.readTree(
                                api.get(leila, JANUARY)
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString())
                        .get("approvedOn")
                        .asText();
        String dayBefore = LocalDate.parse(approvedOn).minusDays(1).toString();

        for (String day : new String[] {dayBefore, "2027-02-06"}) {
            api.post(leila, JANUARY, Map.of("paidOn", day))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("PAYMENT_DATE_INVALID"));
        }
        api.post(leila, JANUARY, Collections.singletonMap("paidOn", null))
                .andExpect(jsonPath("$.code").value("PAYMENT_DATE_INVALID"));
    }

    @Test
    void paysJanuaryOnce() throws Exception {
        giveMehdiHisRib();
        writeFile();

        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidOn").value("2027-01-31"))
                .andExpect(jsonPath("$.file.name").value("paylens-2027-01-transfers.csv"));
        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-31"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_ALREADY_PAID"));
        api.get(leila, "/api/runs")
                .andExpect(jsonPath("$[0].period").value("2027-01"))
                .andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].paidOn").value("2027-01-31"));
    }

    @Test
    void amiraSeesTheDayTheBankPaid() throws Exception {
        String amira = api.bearer("amira@medina-co.tn");
        api.get(amira, "/api/me/payslips/2027-01").andExpect(jsonPath("$.paid").value(false));
        giveMehdiHisRib();
        writeFile();
        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-30")).andExpect(status().isOk());
        entities.flush();

        api.get(amira, "/api/me/payslips/2027-01")
                .andExpect(jsonPath("$.paidOn").value("2027-01-30"))
                .andExpect(jsonPath("$.paid").value(true))
                .andExpect(jsonPath("$.netPay").value("2447.226"));
        api.get(amira, "/api/me/payslips")
                .andExpect(jsonPath("$[0].period").value("2027-01"))
                .andExpect(jsonPath("$[0].paidOn").value("2027-01-30"))
                .andExpect(jsonPath("$[0].paid").value(true));
    }

    @Test
    void historyShowsTheFileAndThePayment() throws Exception {
        giveMehdiHisRib();
        writeFile();
        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-31")).andExpect(status().isOk());

        api.get(leila, "/api/runs/2027-01/events")
                .andExpect(jsonPath("$[0].code").value("PAID"))
                .andExpect(jsonPath("$[0].payment.paidOn").value("2027-01-31"))
                .andExpect(jsonPath("$[0].fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$[1].code").value("PAYMENT_FILE_CREATED"))
                .andExpect(jsonPath("$[1].payment.transfers").value(7))
                .andExpect(jsonPath("$[1].payment.total").value("12760.198"))
                .andExpect(jsonPath("$[2].code").value("APPROVED"));
    }

    @Test
    void aRibChangedAfterTheFileLeavesItsTransfersAlone() throws Exception {
        giveMehdiHisRib();
        writeFile();

        changeRib("0042");

        assertThat(storedRib("0042")).isEqualTo("99045000421337004260");
        assertThat(transferCount()).isEqualTo(7);
    }

    @Test
    void writingTheFileAgainBeforePaymentReplacesItsTransfers() throws Exception {
        giveMehdiHisRib();
        writeFile();
        changeRib("0042");

        assertThat(writeFile()).contains("D;0042;AMIRA BEN SALAH;" + MEHDI_RIB + ";2447.226");
        assertThat(storedRib("0042")).isEqualTo(MEHDI_RIB);
        assertThat(transferCount()).isEqualTo(7);
    }

    @Test
    void aPaidRunGivesBackTheSameFile() throws Exception {
        giveMehdiHisRib();
        String first = writeFile();
        api.post(leila, JANUARY, Map.of("paidOn", "2027-01-31")).andExpect(status().isOk());
        changeRib("0042");

        assertThat(writeFile()).isEqualTo(first);
        api.get(leila, "/api/runs/2027-01/events").andExpect(jsonPath("$[0].code").value("PAID"));
    }

    @Test
    void refusesToPayAMonthThatIsNotApproved() throws Exception {
        api.get(leila, "/api/runs/2026-12/payment")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_APPROVED"));
        api.get(leila, "/api/runs/2026-12/payment/file")
                .andExpect(jsonPath("$.code").value("RUN_NOT_APPROVED"));
    }

    @Test
    void onlyPayrollPays() throws Exception {
        api.get(karim, JANUARY).andExpect(status().isForbidden());
        api.get(api.bearer("amira@medina-co.tn"), JANUARY + "/file")
                .andExpect(status().isForbidden());
    }

    private int transferCount() {
        return jdbc.queryForObject("SELECT count(*) FROM payment_transfer", Integer.class);
    }

    private String storedRib(String number) {
        return jdbc.queryForObject(
                """
                SELECT t.rib FROM payment_transfer t JOIN employee e ON e.id = t.employee_id
                WHERE e.number = ?
                """,
                String.class,
                number);
    }
}
