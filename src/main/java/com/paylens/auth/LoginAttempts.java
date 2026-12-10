package com.paylens.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Blocks a username for 15 minutes after 5 failed sign-ins. Known and unknown emails behave alike.
 */
@Component
class LoginAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK = Duration.ofMinutes(15);

    private record State(int failures, Instant lockedUntil) {}

    private final Map<String, State> states = new ConcurrentHashMap<>();
    private final Clock clock;

    LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    boolean isLocked(String username) {
        State state = states.get(username);
        return state != null
                && state.lockedUntil != null
                && clock.instant().isBefore(state.lockedUntil);
    }

    void failed(String username) {
        Instant now = clock.instant();
        states.compute(
                username,
                (name, state) -> {
                    boolean lockEnded =
                            state != null
                                    && state.lockedUntil != null
                                    && !now.isBefore(state.lockedUntil);
                    int failures = state == null || lockEnded ? 1 : state.failures + 1;
                    return new State(failures, failures >= MAX_FAILURES ? now.plus(LOCK) : null);
                });
    }

    void succeeded(String username) {
        states.remove(username);
    }
}
