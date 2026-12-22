package com.paylens.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylens.period.LockedPeriods;
import com.paylens.support.PostgresTestConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Phase 3 schema: run kinds, payment columns, payslip versions with their family situation. */
@SpringBootTest
@ActiveProfiles("dev")
@Transactional
@Import(PostgresTestConfig.class)
class RunVersionsSchemaTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired LockedPeriods locked;

    private long novemberId() {
        return jdbc.queryForObject(
                "SELECT id FROM payroll_run WHERE period = '2026-11' AND kind = 'REGULAR'",
                Long.class);
    }

    /** An approved correction is closed; a draft one is open. */
    private void insertCorrection(long november, int number, boolean approved) {
        jdbc.update(
                """
                INSERT INTO payroll_run (period, status, opened_by, opened_at, kind, correction_no,
                                         corrects_run_id, reason, approved_by, approved_at)
                VALUES ('2026-11', ?, 1, now(), 'CORRECTION', ?, ?, 'Bonus typed wrong', ?, ?)
                """,
                approved ? "APPROVED" : "DRAFT",
                number,
                november,
                approved ? 1L : null,
                approved ? java.sql.Timestamp.from(java.time.Instant.now()) : null);
    }

    @Test
    void existingRunsAreRegularAndExistingPayslipsAreVersionZero() {
        assertThat(jdbc.queryForList("SELECT DISTINCT kind FROM payroll_run", String.class))
                .containsExactly("REGULAR");
        assertThat(jdbc.queryForList("SELECT DISTINCT version FROM payslip", Integer.class))
                .containsExactly(0);
    }

    @Test
    void everyPayslipStoresTheFamilyItWasCalculatedWith() {
        Map<String, Object> hichem =
                jdbc.queryForMap(
                        """
                        SELECT p.marital_status, p.children FROM payslip p
                        JOIN payroll_run r ON r.id = p.run_id JOIN employee e ON e.id = p.employee_id
                        WHERE r.period = '2026-11' AND e.number = '0008'
                        """);
        assertThat(hichem)
                .containsEntry("marital_status", "HEAD_OF_HOUSEHOLD")
                .containsEntry("children", 3);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payslip WHERE marital_status IS NULL",
                                Integer.class))
                .isZero();
    }

    @Test
    void theMigrationFillsTheFamilyOfPayslipsWrittenBeforeIt() throws Exception {
        jdbc.update("UPDATE payslip SET marital_status = NULL, children = NULL");
        String sql =
                Files.readString(
                        Path.of("src/main/resources/db/migration/V22__payslip_versions.sql"));
        jdbc.update(sql.substring(sql.indexOf("UPDATE payslip")));
        List<Map<String, Object>> sarra =
                jdbc.queryForList(
                        """
                        SELECT p.marital_status, p.children FROM payslip p
                        JOIN employee e ON e.id = p.employee_id WHERE e.number = '0031'
                        """);
        // Sarra's family is missing on her record today, but her stored IRPP had no family
        // deduction.
        assertThat(sarra)
                .isNotEmpty()
                .allSatisfy(
                        row ->
                                assertThat(row)
                                        .containsEntry("marital_status", "SINGLE")
                                        .containsEntry("children", 0));
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payslip WHERE marital_status IS NULL",
                                Integer.class))
                .isZero();
    }

    @Test
    void refusesASecondRegularRunForAMonth() {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "INSERT INTO payroll_run (period, status, opened_by, opened_at) VALUES ('2026-11', 'DRAFT', 1, now())"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void numbersCorrectionsOncePerMonth() {
        long november = novemberId();
        insertCorrection(november, 1, true);
        assertThatThrownBy(() -> insertCorrection(november, 1, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void keepsOneOpenCorrectionPerMonth() {
        long november = novemberId();
        insertCorrection(november, 1, true);
        insertCorrection(november, 2, false);
        assertThatThrownBy(() -> insertCorrection(november, 3, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesACorrectionWithoutAReason() {
        long november = novemberId();
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        """
                                        INSERT INTO payroll_run (period, status, opened_by, opened_at, kind,
                                                                 correction_no, corrects_run_id)
                                        VALUES ('2026-11', 'DRAFT', 1, now(), 'CORRECTION', 1, ?)
                                        """,
                                        november))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesAPaidRunWithoutItsDate() {
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "UPDATE payroll_run SET status = 'PAID' WHERE period = '2026-11'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aPaidMonthStaysLocked() {
        jdbc.update(
                """
                UPDATE payroll_run SET status = 'PAID', paid_on = '2026-11-30', paid_by = approved_by,
                       paid_at = now()
                WHERE period = '2026-11'
                """);
        assertThat(locked.isLocked(LocalDate.of(2026, 11, 15))).isTrue();
        assertThat(locked.isLocked(LocalDate.of(2026, 12, 1))).isFalse();
    }
}
