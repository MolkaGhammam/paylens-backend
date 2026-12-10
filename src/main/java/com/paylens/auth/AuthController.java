package com.paylens.auth;

import com.paylens.api.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Optional;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class AuthController {

    record LoginRequest(@NotBlank String username, @NotBlank String password) {}

    record Me(String username, String fullName, String fullNameAr, Role role) {
        static Me of(AppUser user) {
            return new Me(
                    user.getUsername(), user.getFullName(), user.getFullNameAr(), user.getRole());
        }
    }

    record LoginResponse(String token, Me user) {}

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final LoginAttempts attempts;

    /** Checked when the email is unknown, so that every sign-in takes the same time. */
    private final String unknownUserHash;

    AuthController(
            AppUserRepository users,
            PasswordEncoder encoder,
            TokenService tokens,
            LoginAttempts attempts) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.attempts = attempts;
        this.unknownUserHash = encoder.encode("unknown-user");
    }

    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        encoder.matches("warm-up", unknownUserHash);
        users.findByUsername("");
    }

    @PostMapping("/auth/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        String username = request.username().trim().toLowerCase();
        if (attempts.isLocked(username))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED");
        Optional<AppUser> user = users.findByUsername(username);
        String hash = user.map(AppUser::getPasswordHash).orElse(unknownUserHash);
        if (!encoder.matches(request.password(), hash) || user.isEmpty()) {
            attempts.failed(username);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        }
        attempts.succeeded(username);
        return new LoginResponse(tokens.issue(user.get()), Me.of(user.get()));
    }

    @GetMapping("/me")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        return users.findByUsername(jwt.getSubject())
                .map(Me::of)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED"));
    }
}
