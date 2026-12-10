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
    void seedsNovemberAndDecemberPeriods() {
        List<String> periods =
                jdbc.queryForList(
                        "SELECT period_year || '-' || lpad(period_month::text, 2, '0') FROM pay_period ORDER BY 1",
                        String.class);
        assertThat(periods).containsExactly("2026-11", "2026-12");
    }

    @Test
    void storesMoneyWithThreeDecimals() {
        jdbc.update("UPDATE pay_period SET total_net = 1234.5 WHERE period_month = 11");
        BigDecimal net =
                jdbc.queryForObject(
                        "SELECT total_net FROM pay_period WHERE period_month = 11",
                        BigDecimal.class);
        jdbc.update("UPDATE pay_period SET total_net = NULL WHERE period_month = 11");
        assertThat(net).isEqualByComparingTo("1234.500");
        assertThat(net.scale()).isEqualTo(3);
        Integer scale =
                jdbc.queryForObject(
                        """
                SELECT numeric_scale FROM information_schema.columns
                WHERE table_name = 'pay_period' AND column_name = 'total_net'""",
                        Integer.class);
        assertThat(scale).isEqualTo(3);
    }

    @Test
    void has2026RuleVersionWithValidityDates() {
        Map<String, Object> row =
                jdbc.queryForMap(
                        "SELECT version, valid_from, valid_to FROM rule_version WHERE rule_set = 'TN_PAYROLL'");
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
                VALUES ('TN_PAYROLL', '2027.1', '2027-01-01', NULL, 'test')""");
        assertThat(inserted).isEqualTo(1);
        jdbc.update("DELETE FROM rule_version WHERE version = '2027.1'");
    }

    @Test
    void refusesDuplicatePeriodsForACompany() {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        """
                INSERT INTO pay_period (company_id, period_year, period_month)
                SELECT id, 2026, 12 FROM company"""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
