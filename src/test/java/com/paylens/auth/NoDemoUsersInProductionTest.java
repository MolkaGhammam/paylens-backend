package com.paylens.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.support.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(PostgresTestConfig.class)
class NoDemoUsersInProductionTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void withoutTheDevProfileNoUserExists() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_user", Integer.class)).isZero();
    }
}
