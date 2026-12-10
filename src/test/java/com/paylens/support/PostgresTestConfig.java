package com.paylens.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.PostgreSQLContainer;

/** One real PostgreSQL 16 for all integration tests, and a throwaway JWT secret. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>("postgres:16-alpine");
    }

    @Bean
    DynamicPropertyRegistrar jwtSecret() {
        return registry ->
                registry.add("paylens.jwt.secret", () -> "test-only-secret-0123456789-abcdefghij");
    }
}
