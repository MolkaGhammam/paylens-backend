package com.paylens.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylens.support.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class HelloApiIntegrationTest {

    @Autowired MockMvc mvc;

    @Autowired JdbcTemplate jdbc;

    @Test
    void helloReadsTheCompanyFromPostgres() throws Exception {
        mvc.perform(get("/api/hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Medina Co. SARL (demo company)"))
                .andExpect(jsonPath("$.currency").value("TND"))
                .andExpect(jsonPath("$.messageCode").value("HELLO"));
    }

    @Test
    void helloReturnsWhateverIsInTheDatabase() throws Exception {
        jdbc.update("UPDATE company SET name = 'Changed in the database'");
        try {
            mvc.perform(get("/api/hello"))
                    .andExpect(jsonPath("$.companyName").value("Changed in the database"));
        } finally {
            jdbc.update("UPDATE company SET name = 'Medina Co. SARL (demo company)'");
        }
    }

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
