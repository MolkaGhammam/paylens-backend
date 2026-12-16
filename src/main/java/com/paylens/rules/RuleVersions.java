package com.paylens.rules;

import com.paylens.payroll.engine.IrppBracket;
import com.paylens.payroll.engine.RuleVersion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Loads the payroll rule version in force on a given day. */
@Repository
public class RuleVersions {

    private static final String RULE_SET = "TN_PAYROLL";

    private final JdbcTemplate jdbc;

    public RuleVersions(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<RuleVersion> validOn(LocalDate day) {
        List<Header> found =
                jdbc.query(
                        """
                        SELECT id, version, valid_from, valid_to FROM rule_version
                        WHERE rule_set = ? AND valid_from <= ? AND (valid_to IS NULL OR valid_to >= ?)
                        """,
                        (rs, i) ->
                                new Header(
                                        rs.getLong("id"),
                                        rs.getString("version"),
                                        rs.getObject("valid_from", LocalDate.class),
                                        rs.getObject("valid_to", LocalDate.class)),
                        RULE_SET,
                        day,
                        day);
        return found.stream().findFirst().map(this::load);
    }

    public List<RuleVersion> all() {
        return headers("", RULE_SET).stream().map(this::load).toList();
    }

    public Optional<RuleVersion> byVersion(String version) {
        return headers(" AND version = ?", RULE_SET, version).stream().findFirst().map(this::load);
    }

    private List<Header> headers(String filter, Object... args) {
        return jdbc.query(
                "SELECT id, version, valid_from, valid_to FROM rule_version WHERE rule_set = ?"
                        + filter
                        + " ORDER BY valid_from",
                (rs, i) ->
                        new Header(
                                rs.getLong("id"),
                                rs.getString("version"),
                                rs.getObject("valid_from", LocalDate.class),
                                rs.getObject("valid_to", LocalDate.class)),
                args);
    }

    public long idOf(String version) {
        return jdbc.queryForObject(
                "SELECT id FROM rule_version WHERE rule_set = ? AND version = ?",
                Long.class,
                RULE_SET,
                version);
    }

    private record Header(long id, String version, LocalDate validFrom, LocalDate validTo) {}

    private RuleVersion load(Header header) {
        Map<String, BigDecimal> p = parameters(header.id());
        return new RuleVersion(
                header.version(),
                header.validFrom(),
                header.validTo(),
                required(p, "CNSS_EMPLOYEE_RATE"),
                required(p, "CNSS_EMPLOYER_RATE"),
                required(p, "PRO_EXPENSES_RATE"),
                required(p, "PRO_EXPENSES_CAP"),
                required(p, "HEAD_OF_HOUSEHOLD"),
                required(p, "CHILD"),
                required(p, "CHILD_MAX").intValueExact(),
                required(p, "CSS_RATE"),
                required(p, "CSS_THRESHOLD"),
                required(p, "HOURS_PER_MONTH"),
                required(p, "OVERTIME_PREMIUM"),
                required(p, "DAYS_PER_MONTH"),
                brackets(header.id()));
    }

    private Map<String, BigDecimal> parameters(long versionId) {
        Map<String, BigDecimal> values = new HashMap<>();
        jdbc.query(
                "SELECT code, value FROM rule_parameter WHERE rule_version_id = ?",
                rs -> {
                    values.put(rs.getString("code"), rs.getBigDecimal("value"));
                },
                versionId);
        return values;
    }

    private List<IrppBracket> brackets(long versionId) {
        return jdbc.query(
                """
                SELECT lower_bound, upper_bound, rate FROM irpp_bracket
                WHERE rule_version_id = ? ORDER BY lower_bound
                """,
                (rs, i) ->
                        new IrppBracket(
                                rs.getBigDecimal("lower_bound"),
                                rs.getBigDecimal("upper_bound"),
                                rs.getBigDecimal("rate")),
                versionId);
    }

    private static BigDecimal required(Map<String, BigDecimal> parameters, String code) {
        BigDecimal value = parameters.get(code);
        if (value == null) {
            throw new IllegalStateException("Rule parameter missing: " + code);
        }
        return value;
    }
}
