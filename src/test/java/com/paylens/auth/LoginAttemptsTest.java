package com.paylens.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginAttemptsTest {

    private Instant now = Instant.parse("2026-12-10T10:00:00Z");
    private final Clock clock =
            new Clock() {
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                public Clock withZone(ZoneId zone) {
                    return this;
                }

                public Instant instant() {
                    return now;
                }
            };
    private final LoginAttempts attempts = new LoginAttempts(clock);

    private void fail(int times) {
        for (int i = 0; i < times; i++) attempts.failed("a@x.com");
    }

    @Test
    void fourFailuresDoNotLock() {
        fail(4);
        assertThat(attempts.isLocked("a@x.com")).isFalse();
    }

    @Test
    void fiveFailuresLockForFifteenMinutes() {
        fail(5);
        assertThat(attempts.isLocked("a@x.com")).isTrue();
        now = now.plus(Duration.ofMinutes(14));
        assertThat(attempts.isLocked("a@x.com")).isTrue();
        now = now.plus(Duration.ofMinutes(1));
        assertThat(attempts.isLocked("a@x.com")).isFalse();
    }

    @Test
    void afterTheLockEndsCountingStartsAgain() {
        fail(5);
        now = now.plus(Duration.ofMinutes(15));
        fail(4);
        assertThat(attempts.isLocked("a@x.com")).isFalse();
    }

    @Test
    void aSuccessfulSignInClearsTheCount() {
        fail(4);
        attempts.succeeded("a@x.com");
        fail(4);
        assertThat(attempts.isLocked("a@x.com")).isFalse();
    }

    @Test
    void otherUsersAreNotAffected() {
        fail(5);
        assertThat(attempts.isLocked("b@x.com")).isFalse();
    }
}
