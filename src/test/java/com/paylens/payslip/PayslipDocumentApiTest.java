package com.paylens.payslip;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** US-23: Amira's January payslip as the document she prints, original and corrected. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class PayslipDocumentApiTest {

    private static final String DOCUMENT = "/api/me/payslips/2027-01/document";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired EntityManager entities;

    private Api api;
    private String karim;
    private String leila;
    private String amira;

    @BeforeEach
    void januaryPaid() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
        leila = api.bearer("leila@medina-co.tn");
        amira = api.bearer("amira@medina-co.tn");
        JanuaryStory.approve(api, entities);
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "99123000331061027752"));
        entities.flush();
        api.get(leila, "/api/runs/2027-01/payment/file").andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-01/payment", Map.of("paidOn", "2027-01-31"))
                .andExpect(status().isOk());
        entities.flush();
    }

    private void correctAmira() throws Exception {
        api.post(
                        leila,
                        "/api/runs/2027-01/corrections",
                        Map.of("reason", "Typed wrong", "employeeIds", List.of("0042")))
                .andExpect(status().isCreated());
        entities.flush();
        api.put(karim, "/api/runs/2027-01/corrections/1/inputs/0042/BONUS", Map.of("value", "700"));
        entities.flush();
        api.post(leila, "/api/runs/2027-01/corrections/1/calculate", null)
                .andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-01/corrections/1/approve", null).andExpect(status().isOk());
        entities.flush();
        api.get(leila, "/api/runs/2027-01/corrections/1/payment/file").andExpect(status().isOk());
        api.post(leila, "/api/runs/2027-01/corrections/1/payment", Map.of("paidOn", "2027-02-05"))
                .andExpect(status().isOk());
        entities.flush();
    }

    @Test
    void givesTheOriginalPayslipEverythingTheSheetNeeds() throws Exception {
        api.get(amira, DOCUMENT)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("2027-01"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.versions.length()").value(1))
                .andExpect(jsonPath("$.replaces").doesNotExist())
                .andExpect(jsonPath("$.company.name").value("Medina Co. SARL"))
                .andExpect(
                        jsonPath("$.company.address").value("Rue Hédi Zarrouk, 2026 Sidi Bou Said"))
                .andExpect(jsonPath("$.company.cnssNumber").value("0123456-78"))
                .andExpect(jsonPath("$.company.taxId").value("1234567/A/M/000"))
                .andExpect(jsonPath("$.employee.number").value("0042"))
                .andExpect(jsonPath("$.employee.fullName").value("Amira Ben Salah"))
                .andExpect(jsonPath("$.employee.jobTitle").value("Comptable"))
                .andExpect(jsonPath("$.employee.familySituation").value("SINGLE"))
                .andExpect(jsonPath("$.employee.children").value(0))
                .andExpect(jsonPath("$.employee.ribEnd").value("4260"))
                .andExpect(jsonPath("$.daysPaid").value(31))
                .andExpect(jsonPath("$.daysInPeriod").value(31))
                .andExpect(jsonPath("$.gross").value("3500.000"))
                .andExpect(jsonPath("$.totalEarnings").value("3500.000"))
                .andExpect(jsonPath("$.totalDeductions").value("1052.774"))
                .andExpect(jsonPath("$.netPay").value("2447.226"))
                .andExpect(jsonPath("$.employerCost").value("4097.450"))
                .andExpect(jsonPath("$.ruleVersion").value("2027.1"))
                .andExpect(jsonPath("$.calculatedAt").isNotEmpty())
                .andExpect(jsonPath("$.lines[?(@.code == 'BONUS')].amount").value("500.000"))
                .andExpect(jsonPath("$.payments.length()").value(1))
                .andExpect(jsonPath("$.payments[0].paidOn").value("2027-01-31"))
                .andExpect(jsonPath("$.payments[0].amount").value("2447.226"));
    }

    @Test
    void theNetIsTheEarningsColumnMinusTheDeductionsColumn() throws Exception {
        api.get(amira, DOCUMENT)
                .andExpect(
                        result -> {
                            var doc = json.readTree(result.getResponse().getContentAsString());
                            var net =
                                    new java.math.BigDecimal(doc.get("totalEarnings").asText())
                                            .subtract(
                                                    new java.math.BigDecimal(
                                                            doc.get("totalDeductions").asText()));
                            assertThat(net.toPlainString()).isEqualTo(doc.get("netPay").asText());
                        });
    }

    @Test
    void givesTheCorrectedPayslipAndTheOriginalOnRequest() throws Exception {
        correctAmira();

        api.get(amira, DOCUMENT)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.versions[0].version").value(0))
                .andExpect(jsonPath("$.versions[1].version").value(1))
                .andExpect(jsonPath("$.replaces").isNotEmpty())
                .andExpect(jsonPath("$.netPay").value("2566.447"))
                .andExpect(jsonPath("$.gross").value("3700.000"))
                .andExpect(jsonPath("$.totalDeductions").value("1133.553"))
                .andExpect(jsonPath("$.payments.length()").value(2))
                .andExpect(jsonPath("$.payments[1].paidOn").value("2027-02-05"))
                .andExpect(jsonPath("$.payments[1].amount").value("119.221"));
        api.get(amira, DOCUMENT + "?version=0")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.netPay").value("2447.226"))
                .andExpect(jsonPath("$.replaces").doesNotExist())
                .andExpect(jsonPath("$.versions.length()").value(2));
    }

    @Test
    void neverGivesMoreThanTheLastFourDigitsOfTheRib() throws Exception {
        correctAmira();

        for (String path : List.of(DOCUMENT, DOCUMENT + "?version=0")) {
            String body =
                    api.get(amira, path)
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
            assertThat(body).doesNotContain("99045000421337004260").doesNotContain("421337");
            assertThat(body).doesNotContain("Typed wrong");
        }
    }

    @Test
    void aCorrectionNotYetApprovedIsNotFound() throws Exception {
        api.post(
                        leila,
                        "/api/runs/2027-01/corrections",
                        Map.of("reason", "Typed wrong", "employeeIds", List.of("0042")))
                .andExpect(status().isCreated());
        entities.flush();

        api.get(amira, DOCUMENT + "?version=1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYSLIP_NOT_FOUND"));
    }

    @Test
    void anUnknownVersionOrMonthIsNotFound() throws Exception {
        api.get(amira, DOCUMENT + "?version=9").andExpect(status().isNotFound());
        api.get(amira, "/api/me/payslips/2025-01/document").andExpect(status().isNotFound());
        // December 2026 is open: no payslip to print yet.
        api.get(amira, "/api/me/payslips/2026-12/document").andExpect(status().isNotFound());
    }

    @Test
    void isForEmployeesOnly() throws Exception {
        api.get(karim, DOCUMENT).andExpect(status().isForbidden());
        api.get(leila, DOCUMENT).andExpect(status().isForbidden());
    }
}
