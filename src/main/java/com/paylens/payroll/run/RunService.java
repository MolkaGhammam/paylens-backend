package com.paylens.payroll.run;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUserRepository;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.payroll.run.ReadinessCheck.Person;
import com.paylens.payroll.run.ReadinessCheck.Status;
import com.paylens.payroll.run.RunViews.RunRow;
import com.paylens.payroll.run.RunViews.RunView;
import com.paylens.period.PayPeriod;
import com.paylens.rules.RuleVersions;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunService {

    private final PayrollRunRepository runs;
    private final ReadinessCheck readiness;
    private final RuleVersions rules;
    private final AppUserRepository users;
    private final Clock clock;

    RunService(
            PayrollRunRepository runs,
            ReadinessCheck readiness,
            RuleVersions rules,
            AppUserRepository users,
            Clock clock) {
        this.runs = runs;
        this.readiness = readiness;
        this.rules = rules;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RunRow> list() {
        return runs.findAllByOrderByPeriodDesc().stream().map(this::row).toList();
    }

    @Transactional(readOnly = true)
    public RunView get(String period) {
        PayrollRun run =
                runs.findByPeriod(parse(period).toString())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
        PayPeriod p = PayPeriod.parse(run.getPeriod());
        List<Person> people = readiness.check(p);
        int ready = (int) people.stream().filter(x -> x.status() == Status.READY).count();
        return new RunView(
                run.getPeriod(),
                run.getStatus(),
                ruleVersion(p).version(),
                ready,
                people.size(),
                people);
    }

    /** Opens the run for a month; the month must have a rule version and no run yet. */
    @Transactional
    public RunView open(String period, String username) {
        PayPeriod p = parse(period);
        if (runs.existsByPeriod(p.toString())) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_ALREADY_EXISTS");
        }
        ruleVersion(p);
        Long userId = users.findByUsername(username).orElseThrow().getId();
        runs.save(new PayrollRun(p.toString(), userId, Instant.now(clock)));
        return get(p.toString());
    }

    private RunRow row(PayrollRun run) {
        int toFix =
                run.getStatus() == RunStatus.APPROVED
                        ? 0
                        : (int)
                                readiness.check(PayPeriod.parse(run.getPeriod())).stream()
                                        .filter(x -> x.status() != Status.READY)
                                        .count();
        return new RunRow(run.getPeriod(), run.getStatus(), run.getApprovedAt(), null, toFix);
    }

    private RuleVersion ruleVersion(PayPeriod period) {
        return rules.validOn(period.firstDay())
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_RULE_VERSION"));
    }

    private static PayPeriod parse(String period) {
        try {
            return PayPeriod.parse(period);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
    }
}
