package com.paylens.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {

    private final SecretKey key;

    SecurityConfig(@Value("${paylens.jwt.secret}") String secret) {
        if (secret.length() < 32)
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters");
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        a ->
                                a.requestMatchers(
                                                "/api/auth/login", "/api/hello", "/actuator/health")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/pay-items", "/api/periods/**")
                                        .hasAnyRole("HR", "PAYROLL")
                                        .requestMatchers("/api/periods/**")
                                        .hasRole("HR")
                                        .requestMatchers("/api/employees/*/payslips/**")
                                        .hasAnyRole("HR", "PAYROLL")
                                        .requestMatchers("/api/employees/**")
                                        .hasRole("HR")
                                        .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/runs/*/corrections/*/inputs/**")
                                        .hasRole("HR")
                                        .requestMatchers(
                                                HttpMethod.DELETE,
                                                "/api/runs/*/corrections/*/inputs/**")
                                        .hasRole("HR")
                                        .requestMatchers("/api/runs/**", "/api/rule-versions/**")
                                        .hasRole("PAYROLL")
                                        .requestMatchers("/api/me/payslips/**")
                                        .hasRole("EMPLOYEE")
                                        .anyRequest()
                                        .authenticated())
                .oauth2ResourceServer(
                        o ->
                                o.jwt(jwt -> jwt.jwtAuthenticationConverter(roleConverter()))
                                        .authenticationEntryPoint(
                                                (req, res, e) ->
                                                        problem(
                                                                res,
                                                                HttpStatus.UNAUTHORIZED,
                                                                "UNAUTHENTICATED"))
                                        .accessDeniedHandler(
                                                (req, res, e) ->
                                                        problem(
                                                                res,
                                                                HttpStatus.FORBIDDEN,
                                                                "FORBIDDEN")))
                .exceptionHandling(
                        e ->
                                e.authenticationEntryPoint(
                                                (req, res, ex) ->
                                                        problem(
                                                                res,
                                                                HttpStatus.UNAUTHORIZED,
                                                                "UNAUTHENTICATED"))
                                        .accessDeniedHandler(
                                                (req, res, ex) ->
                                                        problem(
                                                                res,
                                                                HttpStatus.FORBIDDEN,
                                                                "FORBIDDEN")))
                .build();
    }

    private static JwtAuthenticationConverter roleConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    private static void problem(HttpServletResponse response, HttpStatus status, String code)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter()
                .write("{\"status\":%d,\"code\":\"%s\"}".formatted(status.value(), code));
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
