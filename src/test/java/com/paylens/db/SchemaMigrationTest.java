package com.paylens.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylens.support.PostgresTestConfig;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(PostgresTestConfig.class)
class SchemaMigrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void seedsOneFictionalCompany() {
        List<Map<String, Object>> rows =
                jdbc.queryForList("SELECT name, currency, default_language FROM company");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("name", "Medina Co. SARL (demo company)");
        assertThat(rows.get(0)).containsEntry("currency", "TND");
    }

    @Test
    void payrollRunReplacesThePhaseZeroPayPeriod() {
        Integer tables =
                jdbc.queryForObject(
                        "SELECT count(*) FROM information_schema.tables WHERE table_name = 'pay_period'",
                        Integer.class);
        assertThat(tables).isZero();
    }

    @Test
    void storesMoneyWithThreeDecimals() {
        BigDecimal gross =
                jdbc.queryForObject(
                        "SELECT monthly_gross FROM salary ORDER BY id LIMIT 1", BigDecimal.class);
        assertThat(gross.scale()).isEqualTo(3);
        Integer scale =
                jdbc.queryForObject(
                        """
                SELECT numeric_scale FROM information_schema.columns
                WHERE table_name = 'salary' AND column_name = 'monthly_gross'""",
                        Integer.class);
        assertThat(scale).isEqualTo(3);
    }

    @Test
    void has2026RuleVersionWithValidityDates() {
        Map<String, Object> row =
                jdbc.queryForMap(
                        "SELECT version, valid_from, valid_to FROM rule_version WHERE rule_set = 'TN_PAYROLL' ORDER BY valid_from LIMIT 1");
        assertThat(row).containsEntry("version", "2026.1");
        assertThat(row.get("valid_from").toString()).isEqualTo("2026-01-01");
        assertThat(row.get("valid_to").toString()).isEqualTo("2026-12-31");
    }

    @Test
    void refusesOverlappingRuleVersions() {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        """
                INSERT INTO rule_version (rule_set, version, valid_from, valid_to, source)
                VALUES ('TN_PAYROLL', 'overlap', '2026-06-01', '2027-06-30', 'test')"""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void acceptsTheNextYearsRuleVersion() {
        int inserted =
                jdbc.update(
                        """
                INSERT INTO rule_version (rule_set, version, valid_from, valid_to, source)
                VALUES ('TN_PAYROLL', '2028.1', '2028-01-01', NULL, 'test')""");
        assertThat(inserted).isEqualTo(1);
        jdbc.update("DELETE FROM rule_version WHERE version = '2028.1'");
    }

    @Test
    @Transactional
    void refusesTwoRunsForTheSamePeriod() {
        jdbc.update(
                """
                INSERT INTO app_user (username, password_hash, full_name, full_name_ar, role)
                VALUES ('test@example.com', 'x', 'Test', 'Test', 'PAYROLL')""");
        String open =
                """
                INSERT INTO payroll_run (period, opened_by, opened_at)
                SELECT '2026-12', id, now() FROM app_user WHERE username = 'test@example.com'""";
        jdbc.update(open);
        assertThatThrownBy(() -> jdbc.update(open))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
