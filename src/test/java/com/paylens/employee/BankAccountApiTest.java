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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** US-17: HR enters an employee's bank account and job title. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class BankAccountApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    private Api api;
    private String karim;

    @BeforeEach
    void signIn() throws Exception {
        api = new Api(mvc, json);
        karim = api.bearer("karim@medina-co.tn");
    }

    @Test
    void seedsJobTitlesAndEveryRibButMehdis() throws Exception {
        api.get(karim, "/api/employees/0042")
                .andExpect(jsonPath("$.jobTitle").value("Comptable"))
                .andExpect(jsonPath("$.rib").value("99045000421337004260"));
        api.get(karim, "/api/employees/0061")
                .andExpect(jsonPath("$.jobTitle").value("Développeur logiciel"))
                .andExpect(jsonPath("$.rib").value(Matchers.nullValue()));
    }

    @Test
    void savesMehdisRibWithoutTheSpaces() throws Exception {
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "99 123 0003310610277 52"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rib").value("99123000331061027752"));
        api.get(karim, "/api/employees/0061")
                .andExpect(jsonPath("$.rib").value("99123000331061027752"));
    }

    @Test
    void refusesMehdisTypoAndKeepsNothing() throws Exception {
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "99123000331061027725"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RIB_KEY_INVALID"));
        api.get(karim, "/api/employees/0061")
                .andExpect(jsonPath("$.rib").value(Matchers.nullValue()));
    }

    @Test
    void refusesARibWithoutTwentyDigits() throws Exception {
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "9912300033106102775"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RIB_FORMAT_INVALID"));
    }

    @Test
    void answersNotFoundForAnUnknownEmployee() throws Exception {
        api.put(karim, "/api/employees/9999/bank-account", Map.of("rib", "99123000331061027752"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void letsOnlyHrChangeABankAccount() throws Exception {
        String leila = api.bearer("leila@medina-co.tn");
        String amira = api.bearer("amira@medina-co.tn");
        for (String other : new String[] {leila, amira}) {
            api.put(
                            other,
                            "/api/employees/0061/bank-account",
                            Map.of("rib", "99123000331061027752"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void changingTheRibDoesNotSendACalculatedRunBackToDraft() throws Exception {
        String leila = api.bearer("leila@medina-co.tn");
        api.put(
                karim,
                "/api/employees/0031",
                Map.of(
                        "fullName",
                        "Sarra Mejri",
                        "hireDate",
                        "2025-06-15",
                        "familySituation",
                        "SINGLE",
                        "children",
                        0));
        api.post(leila, "/api/runs", Map.of("period", "2027-01")).andExpect(status().isCreated());
        api.post(leila, "/api/runs/2027-01/calculate", null).andExpect(status().isOk());
        api.put(karim, "/api/employees/0061/bank-account", Map.of("rib", "99123000331061027752"))
                .andExpect(status().isOk());
        api.get(leila, "/api/runs/2027-01").andExpect(jsonPath("$.status").value("CALCULATED"));
    }

    @Test
    void updatesTheJobTitleAndKeepsItWhenTheFormLeavesItOut() throws Exception {
        Map<String, Object> amira = new HashMap<>();
        amira.put("fullName", "Amira Ben Salah");
        amira.put("hireDate", "2024-03-01");
        amira.put("familySituation", "SINGLE");
        amira.put("children", 0);
        api.put(karim, "/api/employees/0042", amira)
                .andExpect(jsonPath("$.jobTitle").value("Comptable"));
        amira.put("jobTitle", "Comptable principale");
        api.put(karim, "/api/employees/0042", amira)
                .andExpect(jsonPath("$.jobTitle").value("Comptable principale"));
    }

    @Test
    void seedsTheCompanyTheBankFileAndPayslipsName() {
        Map<String, Object> company =
                jdbc.queryForMap(
                        "SELECT legal_name, address, rib, cnss_employer_number, tax_id FROM company");
        org.assertj.core.api.Assertions.assertThat(company)
                .containsEntry("legal_name", "Medina Co. SARL")
                .containsEntry("address", "Rue Hédi Zarrouk, 2026 Sidi Bou Said")
                .containsEntry("rib", "99123000710042026049")
                .containsEntry("cnss_employer_number", "0123456-78")
                .containsEntry("tax_id", "1234567/A/M/000");
    }

    private Map<String, Object> ines(String rib) {
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Ines Bouzid");
        body.put("number", "0062");
        body.put("hireDate", "2027-01-01");
        body.put("familySituation", "SINGLE");
        body.put("children", 0);
        body.put("monthlyGross", "1900");
        body.put("jobTitle", "Assistante RH");
        body.put("rib", rib);
        return body;
    }

    @Test
    void addsAnEmployeeWithJobTitleAndRib() throws Exception {
        api.post(karim, "/api/employees", ines("99 123 0003310610277 52"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobTitle").value("Assistante RH"))
                .andExpect(jsonPath("$.rib").value("99123000331061027752"));
    }

    @Test
    void addsNobodyWhenTheRibIsWrong() throws Exception {
        api.post(karim, "/api/employees", ines("99123000331061027725"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RIB_KEY_INVALID"));
        api.get(karim, "/api/employees/0062").andExpect(status().isNotFound());
    }
}
