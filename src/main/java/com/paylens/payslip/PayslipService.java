package com.paylens.payslip;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylens.api.ApiException;
import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.money.Money;
import com.paylens.payslip.PayslipViews.Detail;
import com.paylens.payslip.PayslipViews.Line;
import com.paylens.payslip.PayslipViews.Row;
import com.paylens.payslip.PayslipViews.Status;
import com.paylens.period.PayPeriod;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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

    PayslipService(
            JdbcTemplate jdbc,
            EmployeeRepository employees,
            ObjectMapper json,
            Comparisons comparisons) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.json = json;
        this.comparisons = comparisons;
    }

    /** Newest month first: approved months with the net pay, open months as not ready. */
    public List<Row> mine(String username) {
        Optional<Employee> me = employeeOf(username);
        if (me.isEmpty()) {
            return List.of();
        }
        List<Row> rows = new ArrayList<>();
        jdbc.query(
                """
                SELECT r.period, r.status, r.paid_on, p.net FROM payroll_run r
                LEFT JOIN payslip p ON p.run_id = r.id AND p.employee_id = ?
                WHERE r.kind = 'REGULAR'
                ORDER BY r.period DESC
                """,
                rs -> {
                    String period = rs.getString("period");
                    BigDecimal net = rs.getBigDecimal("net");
                    if (approved(rs.getString("status"))) {
                        if (net != null) {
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
                                            "PAID".equals(rs.getString("status"))));
                        }
                    } else if (me.get().isActiveIn(PayPeriod.parse(period))) {
                        rows.add(new Row(period, Status.NOT_READY, null, null, null, null));
                    }
                },
                me.get().getId());
        return rows;
    }

    public Detail mine(String username, String period) {
        Employee me = employeeOf(username).orElseThrow(PayslipService::notFound);
        String status = runStatus(period).orElseThrow(PayslipService::notFound);
        if (!approved(status)) {
            if (!me.isActiveIn(PayPeriod.parse(period))) {
                throw notFound();
            }
            return Detail.notReady(period);
        }
        return stored(me, period).orElseThrow(PayslipService::notFound);
    }

    /** HR and payroll also see a calculated month before it is approved. */
    public Detail ofEmployee(String number, String period) {
        Employee employee =
                employees
                        .findByNumber(number)
                        .orElseThrow(
                                () -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
        runStatus(period).orElseThrow(PayslipService::notFound);
        return stored(employee, period).orElseThrow(PayslipService::notFound);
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

    private Optional<Detail> stored(Employee employee, String period) {
        return jdbc
                .query(
                        """
                        SELECT p.id, p.gross, p.net, p.employer_cost, p.calculated_at, v.version,
                               v.valid_from, r.status, r.paid_on
                        FROM payslip p
                        JOIN payroll_run r ON r.id = p.run_id
                        JOIN rule_version v ON v.id = p.rule_version_id
                        WHERE r.period = ? AND r.kind = 'REGULAR' AND p.employee_id = ?
                        """,
                        (rs, i) -> detail(rs, employee, period),
                        period,
                        employee.getId())
                .stream()
                .findFirst();
    }

    private Detail detail(ResultSet rs, Employee employee, String period) throws SQLException {
        List<Line> lines = lines(rs.getLong("id"));
        int[] days = PayslipViews.days(lines);
        return new Detail(
                period,
                approved(rs.getString("status")) ? Status.APPROVED : Status.NOT_READY,
                money(rs, "net"),
                money(rs, "gross"),
                money(rs, "employer_cost"),
                PayslipViews.taxes(lines),
                payDay(rs, period),
                rs.getString("version"),
                rs.getObject("valid_from", LocalDate.class),
                rs.getObject("calculated_at", OffsetDateTime.class).toInstant(),
                days[0],
                days[1],
                comparisons.ofEmployee(employee.getId(), PayPeriod.parse(period)).orElse(null),
                lines,
                "PAID".equals(rs.getString("status")));
    }

    /** The day the bank paid, or the last day of the month while the run is not paid. */
    private static LocalDate payDay(ResultSet rs, String period) throws SQLException {
        LocalDate paidOn = rs.getObject("paid_on", LocalDate.class);
        return paidOn != null ? paidOn : PayPeriod.parse(period).lastDay();
    }

    private List<Line> lines(long payslipId) {
        return jdbc.query(
                """
                SELECT code, section, amount, inputs::text AS inputs FROM payslip_line
                WHERE payslip_id = ? ORDER BY position
                """,
                (rs, i) ->
                        new Line(
                                rs.getString("code"),
                                rs.getString("section"),
                                money(rs, "amount"),
                                inputs(rs.getString("inputs"))),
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
