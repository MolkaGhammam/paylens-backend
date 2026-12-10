package com.paylens.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class JwtSecretTest {

    @Test
    void aShortSecretStopsTheApplicationFromStarting() {
        assertThatThrownBy(() -> new SecurityConfig("too-short"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
