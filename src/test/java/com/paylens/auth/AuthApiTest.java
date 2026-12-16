package com.paylens.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.support.PostgresTestConfig;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@ExtendWith(OutputCaptureExtension.class)
@Import(PostgresTestConfig.class)
class AuthApiTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    @Autowired JdbcTemplate jdbc;

    private ResultActions login(String username, String password) throws Exception {
        String body = json.writeValueAsString(Map.of("username", username, "password", password));
        return mvc.perform(
                post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String bearer(String username) throws Exception {
        String body = login(username, "password").andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    @Test
    void rightPasswordSignsInWithTheRole() throws Exception {
        login("leila@medina-co.tn", "password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("PAYROLL"))
                .andExpect(jsonPath("$.user.fullName").value("Leila Trabelsi"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void wrongPasswordIsRefused() throws Exception {
        login("leila@medina-co.tn", "not-it")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void unknownUserGetsTheSameRefusal() throws Exception {
        login("nobody@example.com", "password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void emptyFieldsAreInvalid() throws Exception {
        login("", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void meNeedsAToken() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void meReturnsTheSignedInPerson() throws Exception {
        mvc.perform(get("/api/me").header("Authorization", bearer("amira@medina-co.tn")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("amira@medina-co.tn"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.fullNameAr").value("أميرة بن صالح"));
    }

    @Test
    void aTamperedTokenIsRefused() throws Exception {
        mvc.perform(get("/api/me").header("Authorization", bearer("amira@medina-co.tn") + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void approveIsForbiddenForHr() throws Exception {
        mvc.perform(
                        post("/api/runs/2026-12/approve")
                                .header("Authorization", bearer("karim@medina-co.tn")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void approveIsAllowedThroughForPayroll() throws Exception {
        mvc.perform(
                        post("/api/runs/2026-12/approve")
                                .header("Authorization", bearer("leila@medina-co.tn")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUN_NOT_CALCULATED"));
    }

    @Test
    void employeeCannotReachHrOrPayrollRoutes() throws Exception {
        String amira = bearer("amira@medina-co.tn");
        mvc.perform(get("/api/employees").header("Authorization", amira))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/runs").header("Authorization", amira))
                .andExpect(status().isForbidden());
    }

    @Test
    void payslipsByEmployeeIdAreForHrAndPayrollOnly() throws Exception {
        mvc.perform(
                        get("/api/employees/1/payslips/2026-11")
                                .header("Authorization", bearer("amira@medina-co.tn")))
                .andExpect(status().isForbidden());
        mvc.perform(
                        get("/api/employees/1/payslips/2026-11")
                                .header("Authorization", bearer("leila@medina-co.tn")))
                .andExpect(status().isNotFound());
    }

    @Test
    void passwordsAreStoredAsBcryptHashes() {
        List<String> hashes = jdbc.queryForList("SELECT password_hash FROM app_user", String.class);
        assertThat(hashes)
                .hasSize(4)
                .allSatisfy(hash -> assertThat(hash).startsWith("$2a$").isNotEqualTo("password"));
    }

    @Test
    void passwordsAreNeverLogged(CapturedOutput output) throws Exception {
        login("amira@medina-co.tn", "Sup3r-secret-pw-xyz").andExpect(status().isUnauthorized());
        assertThat(output.getAll()).doesNotContain("Sup3r-secret-pw-xyz");
    }

    @Test
    void fifthFailedAttemptLocksTheAccountEvenForTheRightPassword() throws Exception {
        for (int i = 0; i < 5; i++)
            login("sami@medina-co.tn", "wrong").andExpect(status().isUnauthorized());
        login("sami@medina-co.tn", "password")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void anUnknownEmailTakesAsLongAsAWrongPassword() throws Exception {
        long known = 0;
        long unknown = 0;
        for (int i = 0; i < 3; i++) {
            long start = System.nanoTime();
            login("karim@medina-co.tn", "wrong");
            known += System.nanoTime() - start;
            start = System.nanoTime();
            login("ghost" + i + "@example.com", "wrong");
            unknown += System.nanoTime() - start;
        }
        assertThat(unknown).isGreaterThan(known / 2);
    }
}
