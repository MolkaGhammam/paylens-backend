package com.paylens.payslip;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.api.ApiException;
import com.paylens.correction.CorrectionSummaries;
import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.money.Money;
import com.paylens.payslip.PayslipViews.Correction;
import com.paylens.payslip.PayslipViews.Detail;
import com.paylens.payslip.PayslipViews.Line;
import com.paylens.payslip.PayslipViews.PaymentInfo;
import com.paylens.payslip.PayslipViews.Row;
import com.paylens.payslip.PayslipViews.Status;
import com.paylens.payslip.PayslipViews.VersionInfo;
import com.paylens.period.PayPeriod;
import com.paylens.period.Today;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads stored payslips as they were calculated. An employee sees a month only once its run is
 * approved; before that the month shows as not ready, with no amounts.
 */
@Service
@Transactional(readOnly = true)
public class PayslipService {

    private static final TypeReference<Map<String, Object>> INPUTS = new TypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final EmployeeRepository employees;
    private final ObjectMapper json;
    private final Comparisons comparisons;
    private final CorrectionSummaries corrections;

    PayslipService(
            JdbcTemplate jdbc,
            EmployeeRepository employees,
            ObjectMapper json,
            Comparisons comparisons,
            CorrectionSummaries corrections) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.json = json;
        this.comparisons = comparisons;
        this.corrections = corrections;
    }

    /** Newest month first: approved months with the latest net pay, open months as not ready. */
    public List<Row> mine(String username) {
        Optional<Employee> me = employeeOf(username);
        if (me.isEmpty()) {
            return List.of();
        }
        List<Row> rows = new ArrayList<>();
        jdbc.query(
                """
                SELECT r.period, r.status, r.paid_on, l.net, l.version, l.approved_at
                FROM payroll_run r
                LEFT JOIN LATERAL (
                    SELECT p.net, p.version, c.approved_at
                    FROM payslip p JOIN payroll_run c ON c.id = p.run_id
                    WHERE c.period = r.period AND p.employee_id = ?
                      AND (c.kind = 'REGULAR' OR c.status IN ('APPROVED', 'PAID'))
                    ORDER BY p.version DESC LIMIT 1) l ON true
                WHERE r.kind = 'REGULAR'
                ORDER BY r.period DESC
                """,
                rs -> {
                    String period = rs.getString("period");
                    BigDecimal net = rs.getBigDecimal("net");
                    if (approved(rs.getString("status"))) {
                        if (net != null) {
                            int version = rs.getInt("version");
                            rows.add(
                                    new Row(
                                            period,
                                            Status.APPROVED,
                                            Money.of(net).toString(),
                                            payDay(rs, period),
                                            comparisons
                                                    .ofEmployee(
                                                            me.get().getId(),
                                                            PayPeriod.parse(period))
                                                    .orElse(null),
                                            "PAID".equals(rs.getString("status")),
                                            version,
                                            version == 0
                                                    ? null
                                                    : rs.getObject(
                                                                    "approved_at",
                                                                    OffsetDateTime.class)
                                                            .toInstant()));
                        }
                    } else if (me.get().isActiveIn(PayPeriod.parse(period))) {
                        rows.add(
                                new Row(
                                        period,
                                        Status.NOT_READY,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null));
                    }
                },
                me.get().getId());
        return rows;
    }

    /** version is null for the latest approved one; an unapproved or unknown one is not found. */
    public Detail mine(String username, String period, Integer version) {
        Employee me = employeeOf(username).orElseThrow(PayslipService::notFound);
        String status = runStatus(period).orElseThrow(PayslipService::notFound);
        if (!approved(status)) {
            if (version != null || !me.isActiveIn(PayPeriod.parse(period))) {
                throw notFound();
            }
            return Detail.notReady(period);
        }
        return stored(me, period, version).orElseThrow(PayslipService::notFound);
    }

    /** HR and payroll also see a calculated month before it is approved. */
    public Detail ofEmployee(String number, String period, Integer version) {
        Employee employee =
                employees
                        .findByNumber(number)
                        .orElseThrow(
                                () -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
        runStatus(period).orElseThrow(PayslipService::notFound);
        return stored(employee, period, version).orElseThrow(PayslipService::notFound);
    }

    private Optional<Employee> employeeOf(String username) {
        List<Long> ids =
                jdbc.queryForList(
                        "SELECT employee_id FROM app_user WHERE username = ? AND employee_id IS NOT NULL",
                        Long.class,
                        username);
        return ids.stream().findFirst().flatMap(employees::findById);
    }

    private Optional<String> runStatus(String period) {
        try {
            PayPeriod.parse(period);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
        return jdbc
                .queryForList(
                        "SELECT status FROM payroll_run WHERE period = ? AND kind = 'REGULAR'",
                        String.class,
                        period)
                .stream()
                .findFirst();
    }

    /**
     * Only approved versions are read, plus the regular run's own payslip for HR and payroll while
     * it is calculated. The newest is the default.
     */
    private Optional<Detail> stored(Employee employee, String period, Integer version) {
        return jdbc
                .query(
                        """
                        SELECT p.id, p.version, p.replaces_payslip_id, p.gross, p.net,
                               p.employer_cost, p.calculated_at, v.version AS rules,
                               v.valid_from, r.id AS run_id, r.status, r.paid_on, r.approved_at,
                               r.correction_no
                        FROM payslip p
                        JOIN payroll_run r ON r.id = p.run_id
                        JOIN rule_version v ON v.id = p.rule_version_id
                        WHERE r.period = ? AND p.employee_id = ?
                          AND (r.kind = 'REGULAR' OR r.status IN ('APPROVED', 'PAID'))
                          AND (CAST(? AS INTEGER) IS NULL OR p.version = ?)
                        ORDER BY p.version DESC LIMIT 1
                        """,
                        (rs, i) -> detail(rs, employee, period),
                        period,
                        employee.getId(),
                        version,
                        version)
                .stream()
                .findFirst();
    }

    private Detail detail(ResultSet rs, Employee employee, String period) throws SQLException {
        long id = rs.getLong("id");
        int version = rs.getInt("version");
        List<Line> lines = lines(id, rs.getObject("replaces_payslip_id", Long.class));
        int[] days = PayslipViews.days(lines);
        List<VersionInfo> versions = versions(employee, period);
        boolean latest = versions.getFirst().version() == version;
        Long replaces = rs.getObject("replaces_payslip_id", Long.class);
        return new Detail(
                period,
                approved(rs.getString("status")) ? Status.APPROVED : Status.NOT_READY,
                money(rs, "net"),
                money(rs, "gross"),
                money(rs, "employer_cost"),
                PayslipViews.taxes(lines),
                version == 0 ? payDay(rs, period) : correctionDay(rs),
                rs.getString("rules"),
                rs.getObject("valid_from", LocalDate.class),
                rs.getObject("calculated_at", OffsetDateTime.class).toInstant(),
                days[0],
                days[1],
                latest
                        ? comparisons
                                .ofEmployee(employee.getId(), PayPeriod.parse(period))
                                .orElse(null)
                        : null,
                lines,
                "PAID".equals(rs.getString("status")),
                version,
                versions,
                version == 0 ? null : correction(rs, employee, replaces),
                replaces == null ? null : previousVersion(replaces),
                payments(employee, period, version));
    }

    /** Every version the employee may read, newest first. */
    private List<VersionInfo> versions(Employee employee, String period) {
        return jdbc.query(
                """
                SELECT p.version, coalesce(r.approved_at, p.calculated_at) AS at
                FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                WHERE r.period = ? AND p.employee_id = ?
                  AND (r.kind = 'REGULAR' OR r.status IN ('APPROVED', 'PAID'))
                ORDER BY p.version DESC
                """,
                (rs, i) ->
                        new VersionInfo(
                                rs.getInt("version"),
                                rs.getObject("at", OffsetDateTime.class).toInstant()),
                period,
                employee.getId());
    }

    private Correction correction(ResultSet rs, Employee employee, Long replaces)
            throws SQLException {
        BigDecimal before =
                jdbc.queryForObject(
                        "SELECT net FROM payslip WHERE id = ?", BigDecimal.class, replaces);
        return new Correction(
                rs.getInt("correction_no"),
                rs.getObject("approved_at", OffsetDateTime.class).toInstant(),
                corrections.changes(rs.getLong("run_id"), employee.getId()),
                Money.of(rs.getBigDecimal("net")).minus(Money.of(before)).toString(),
                rs.getObject("paid_on", LocalDate.class));
    }

    private int previousVersion(long payslipId) {
        return jdbc.queryForObject(
                "SELECT version FROM payslip WHERE id = ?", Integer.class, payslipId);
    }

    /** The original net, then every positive difference up to this version, with its paid day. */
    private List<PaymentInfo> payments(Employee employee, String period, int version) {
        return jdbc.query(
                """
                SELECT r.paid_on, p.net - coalesce(o.net, 0) AS amount
                FROM payslip p
                JOIN payroll_run r ON r.id = p.run_id
                LEFT JOIN payslip o ON o.id = p.replaces_payslip_id
                WHERE r.period = ? AND p.employee_id = ? AND p.version <= ?
                  AND r.status IN ('APPROVED', 'PAID')
                  AND p.net - coalesce(o.net, 0) > 0
                ORDER BY p.version
                """,
                (rs, i) ->
                        new PaymentInfo(
                                rs.getObject("paid_on", LocalDate.class), money(rs, "amount")),
                period,
                employee.getId(),
                version);
    }

    /** A correction is paid on its own day; until then, its approval day. */
    private static LocalDate correctionDay(ResultSet rs) throws SQLException {
        LocalDate paidOn = rs.getObject("paid_on", LocalDate.class);
        return paidOn != null
                ? paidOn
                : Today.dateOf(rs.getObject("approved_at", OffsetDateTime.class).toInstant());
    }

    /** The day the bank paid, or the last day of the month while the run is not paid. */
    private static LocalDate payDay(ResultSet rs, String period) throws SQLException {
        LocalDate paidOn = rs.getObject("paid_on", LocalDate.class);
        return paidOn != null ? paidOn : PayPeriod.parse(period).lastDay();
    }

    /**
     * was is read from the stored lines of the payslip this one replaced, when the amount moved.
     */
    private List<Line> lines(long payslipId, Long replaces) {
        Map<String, String> before = new HashMap<>();
        if (replaces != null) {
            jdbc.query(
                    "SELECT code, amount FROM payslip_line WHERE payslip_id = ?",
                    rs -> {
                        before.put(
                                rs.getString("code"),
                                Money.of(rs.getBigDecimal("amount")).toString());
                    },
                    replaces);
        }
        return jdbc.query(
                """
                SELECT code, section, amount, inputs::text AS inputs FROM payslip_line
                WHERE payslip_id = ? ORDER BY position
                """,
                (rs, i) -> {
                    String amount = money(rs, "amount");
                    String was = before.get(rs.getString("code"));
                    return new Line(
                            rs.getString("code"),
                            rs.getString("section"),
                            amount,
                            inputs(rs.getString("inputs")),
                            was == null || was.equals(amount) ? null : was);
                },
                payslipId);
    }

    private Map<String, Object> inputs(String text) {
        try {
            return json.readValue(text, INPUTS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored inputs are not valid JSON", e);
        }
    }

    private static String money(ResultSet rs, String column) throws SQLException {
        return Money.of(rs.getBigDecimal(column)).toString();
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PAYSLIP_NOT_FOUND");
    }

    /** A paid run is still approved: its payslips are final. */
    private static boolean approved(String runStatus) {
        return "APPROVED".equals(runStatus) || "PAID".equals(runStatus);
    }
}
