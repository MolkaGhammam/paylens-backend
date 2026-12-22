package com.paylens.payment;

import com.paylens.payment.PaymentViews.Due;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** What a run owes each employee, and the transfers its bank file stored. */
@Component
class Transfers {

    private static final RowMapper<Due> DUE =
            (rs, i) ->
                    new Due(
                            rs.getLong("employee_id"),
                            rs.getString("number"),
                            rs.getString("full_name"),
                            rs.getString("rib"),
                            rs.getBigDecimal("amount"));

    private final JdbcTemplate jdbc;

    Transfers(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * What the run pays above zero, with today's RIB: the net of a regular payslip, the difference
     * with the payslip it replaces for a correction.
     */
    List<Due> due(long runId) {
        return jdbc.query(
                """
                SELECT e.id AS employee_id, e.number, e.rib, p.net - coalesce(o.net, 0) AS amount,
                       trim(e.first_name || ' ' || e.last_name) AS full_name
                FROM payslip p
                JOIN employee e ON e.id = p.employee_id
                LEFT JOIN payslip o ON o.id = p.replaces_payslip_id
                WHERE p.run_id = ? AND p.net - coalesce(o.net, 0) > 0
                ORDER BY e.number
                """,
                DUE,
                runId);
    }

    /** The transfers of the last bank file, with the RIB it used. */
    List<Due> stored(long runId) {
        return jdbc.query(
                """
                SELECT t.employee_id, e.number, t.rib, t.amount,
                       trim(e.first_name || ' ' || e.last_name) AS full_name
                FROM payment_transfer t JOIN employee e ON e.id = t.employee_id
                WHERE t.run_id = ?
                ORDER BY e.number
                """,
                DUE,
                runId);
    }

    void replace(long runId, List<Due> dues) {
        jdbc.update("DELETE FROM payment_transfer WHERE run_id = ?", runId);
        for (Due d : dues) {
            jdbc.update(
                    "INSERT INTO payment_transfer (run_id, employee_id, rib, amount) VALUES (?, ?, ?, ?)",
                    runId,
                    d.employeeId(),
                    d.rib(),
                    d.amount());
        }
    }
}
