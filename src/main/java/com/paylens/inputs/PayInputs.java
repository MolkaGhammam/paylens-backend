package com.paylens.inputs;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUserRepository;
import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.inputs.InputViews.Input;
import com.paylens.inputs.InputViews.Item;
import com.paylens.inputs.InputViews.PeriodInputs;
import com.paylens.inputs.InputViews.Row;
import com.paylens.money.Money;
import com.paylens.payroll.engine.PayInput;
import com.paylens.payroll.engine.PayItem;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.period.LockedPeriods;
import com.paylens.period.PayPeriod;
import com.paylens.rules.RuleVersions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** HR's monthly inputs (US-12): one value per employee, item and period. */
@Service
public class PayInputs {

    private final JdbcTemplate jdbc;
    private final EmployeeRepository employees;
    private final AppUserRepository users;
    private final LockedPeriods locked;
    private final RuleVersions rules;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    PayInputs(
            JdbcTemplate jdbc,
            EmployeeRepository employees,
            AppUserRepository users,
            LockedPeriods locked,
            RuleVersions rules,
            ApplicationEventPublisher events,
            Clock clock) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.users = users;
        this.locked = locked;
        this.rules = rules;
        this.events = events;
        this.clock = clock;
    }

    public PayPeriod openPeriod() {
        return PayPeriod.of(locked.firstOpenDay());
    }

    public List<Item> items() {
        return jdbc.query(
                "SELECT code, section, unit FROM pay_item ORDER BY sort_order",
                (rs, i) ->
                        new Item(
                                rs.getString("code"),
                                rs.getString("section"),
                                rs.getString("unit")));
    }

    @Transactional(readOnly = true)
    public PeriodInputs of(String period) {
        PayPeriod p = parse(period);
        Map<Long, List<Input>> stored = stored(p);
        List<Row> rows =
                employees.findAllByOrderByNumber().stream()
                        .filter(e -> e.isActiveIn(p))
                        .map(e -> row(e, p, stored.getOrDefault(e.getId(), List.of())))
                        .toList();
        return new PeriodInputs(p.toString(), locked.isLocked(p.firstDay()), rows, null);
    }

    @Transactional
    public PeriodInputs put(String period, String number, String item, String value, String by) {
        return put(period, number, item, value, by, Instant.now(clock));
    }

    /** The demo story enters its inputs at their own time; the API always uses now. */
    @Transactional
    public PeriodInputs put(
            String period, String number, String item, String value, String by, Instant at) {
        PayPeriod p = parse(period);
        Employee employee = activeEmployee(p, number);
        BigDecimal amount = value(unitOf(item), value, p);
        jdbc.update(
                """
                INSERT INTO pay_input (period, employee_id, item_code, value, entered_by, entered_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (period, employee_id, item_code)
                DO UPDATE SET value = EXCLUDED.value, entered_by = EXCLUDED.entered_by,
                              entered_at = EXCLUDED.entered_at
                """,
                p.toString(),
                employee.getId(),
                item,
                amount,
                userId(by),
                java.sql.Timestamp.from(at));
        return changed(p, employee, item, by, at);
    }

    @Transactional
    public PeriodInputs remove(String period, String number, String item, String by) {
        PayPeriod p = parse(period);
        Employee employee = activeEmployee(p, number);
        unitOf(item);
        jdbc.update(
                "DELETE FROM pay_input WHERE period = ? AND employee_id = ? AND item_code = ?",
                p.toString(),
                employee.getId(),
                item);
        return changed(p, employee, item, by, Instant.now(clock));
    }

    /** What the engine needs for a period, by employee id. */
    @Transactional(readOnly = true)
    public Map<Long, List<PayInput>> forEngine(PayPeriod period) {
        Map<Long, List<PayInput>> byEmployee = new HashMap<>();
        jdbc.query(
                "SELECT employee_id, item_code, value FROM pay_input WHERE period = ?",
                rs -> {
                    byEmployee
                            .computeIfAbsent(rs.getLong("employee_id"), k -> new ArrayList<>())
                            .add(
                                    new PayInput(
                                            PayItem.valueOf(rs.getString("item_code")),
                                            rs.getBigDecimal("value")));
                },
                period.toString());
        return byEmployee;
    }

    public int count(PayPeriod period) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM pay_input WHERE period = ?",
                Integer.class,
                period.toString());
    }

    private PeriodInputs changed(PayPeriod p, Employee e, String item, String by, Instant at) {
        events.publishEvent(new InputsChanged(p.toString(), e.fullName(), item, by, at));
        return of(p.toString());
    }

    private Map<Long, List<Input>> stored(PayPeriod p) {
        Map<Long, List<Input>> byEmployee = new HashMap<>();
        jdbc.query(
                """
                SELECT i.employee_id, i.item_code, i.value, t.unit FROM pay_input i
                JOIN pay_item t ON t.code = i.item_code
                WHERE i.period = ? ORDER BY t.sort_order
                """,
                rs -> {
                    byEmployee
                            .computeIfAbsent(rs.getLong("employee_id"), k -> new ArrayList<>())
                            .add(
                                    new Input(
                                            rs.getString("item_code"),
                                            text(rs.getString("unit"), rs.getBigDecimal("value"))));
                },
                p.toString());
        return byEmployee;
    }

    private static Row row(Employee e, PayPeriod p, List<Input> inputs) {
        LocalDate end = e.getEndDate();
        return new Row(
                e.getNumber(),
                e.fullName(),
                p.contains(e.getHireDate()) ? e.getHireDate() : null,
                end != null && p.contains(end) ? end : null,
                inputs);
    }

    public static String text(String unit, BigDecimal value) {
        return "AMOUNT".equals(unit)
                ? Money.of(value).toString()
                : value.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }

    private Employee activeEmployee(PayPeriod p, String number) {
        if (locked.isLocked(p.firstDay())) {
            throw new ApiException(HttpStatus.CONFLICT, "INPUT_PERIOD_LOCKED");
        }
        Employee e =
                employees
                        .findByNumber(number)
                        .orElseThrow(
                                () -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
        if (!e.isActiveIn(p)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "EMPLOYEE_NOT_ACTIVE");
        }
        return e;
    }

    /** A typed value for an item of a period, checked by the rules every input follows. */
    public BigDecimal parse(String item, String text, PayPeriod p) {
        return value(unitOf(item), text, p);
    }

    public String unitOf(String item) {
        return jdbc
                .queryForList("SELECT unit FROM pay_item WHERE code = ?", String.class, item)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PAY_ITEM_NOT_FOUND"));
    }

    /**
     * Above zero; amounts with up to 3 decimals, hours and days up to 2; absence within a month.
     */
    private BigDecimal value(String unit, String text, PayPeriod p) {
        String v = text == null ? "" : text.trim();
        int decimals = "AMOUNT".equals(unit) ? 3 : 2;
        if (!v.matches("\\d{1,9}(\\.\\d{1," + decimals + "})?")
                || new BigDecimal(v).signum() <= 0) {
            throw invalid();
        }
        BigDecimal value = new BigDecimal(v);
        if ("DAYS".equals(unit) && value.compareTo(daysPerMonth(p)) > 0) {
            throw invalid();
        }
        return value;
    }

    private BigDecimal daysPerMonth(PayPeriod p) {
        return rules.validOn(p.firstDay())
                .map(RuleVersion::daysPerMonth)
                .orElse(BigDecimal.valueOf(26));
    }

    private Long userId(String username) {
        return users.findByUsername(username).orElseThrow().getId();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INPUT_VALUE_INVALID");
    }

    private static PayPeriod parse(String period) {
        try {
            return PayPeriod.parse(period);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
    }
}
