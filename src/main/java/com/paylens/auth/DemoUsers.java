package com.paylens.auth;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** The four demo people. They exist only in the dev profile, never in production. */
@Component
@Profile("dev")
@Order(1)
class DemoUsers implements ApplicationRunner {

    private static final String PASSWORD = "password";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    DemoUsers(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String hash = encoder.encode(PASSWORD);
        add("amira", "Amira Ben Salah", "أميرة بن صالح", Role.EMPLOYEE, hash);
        add("karim", "Karim Haddad", "كريم حداد", Role.HR, hash);
        add("leila", "Leila Trabelsi", "ليلى الطرابلسي", Role.PAYROLL, hash);
        add("sami", "Sami Mansour", "سامي المنصور", Role.ADMIN, hash);
        jdbc.update(
                """
                UPDATE app_user SET employee_id = (SELECT id FROM employee WHERE number = '0042')
                WHERE username = 'amira@medina-co.tn' AND employee_id IS NULL""");
    }

    private void add(String name, String fullName, String fullNameAr, Role role, String hash) {
        jdbc.update(
                """
                INSERT INTO app_user (username, password_hash, full_name, full_name_ar, role)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (username) DO NOTHING""",
                name + "@medina-co.tn",
                hash,
                fullName,
                fullNameAr,
                role.name());
    }
}
