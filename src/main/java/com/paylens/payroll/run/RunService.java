package com.paylens.payroll.run;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUser;
import com.paylens.auth.AppUserRepository;
import com.paylens.correction.CorrectionSummaries;
import com.paylens.inputs.PayInputs;
import com.paylens.money.Money;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.payroll.run.ReadinessCheck.Person;
import com.paylens.payroll.run.ReadinessCheck.Status;
import com.paylens.payroll.run.RunEvent.Type;
import com.paylens.payroll.run.RunHistory.Event;
import com.paylens.payroll.run.RunViews.Approval;
import com.paylens.payroll.run.RunViews.RunRow;
import com.paylens.payroll.run.RunViews.RunView;
import com.paylens.payroll.run.RunViews.Totals;
import com.paylens.payslip.Comparisons;
import com.paylens.payslip.Comparisons.RunChange;
import com.paylens.payslip.PayslipRepository;
import com.paylens.payslip.RunTotals;
import com.paylens.period.PayPeriod;
import com.paylens.rules.RuleVersions;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunService {

    private final PayrollRunRepository runs;
    private final ReadinessCheck readiness;
    private final RunCalculation calculation;
    private final PayslipRepository payslips;
    private final RunHistory history;
    private final RuleVersions rules;
    private final AppUserRepository users;
    private final Comparisons comparisons;
    private final PayInputs inputs;
    private final CorrectionSummaries corrections;
    private final Clock clock;

    RunService(
            PayrollRunRepository runs,
            ReadinessCheck readiness,
            RunCalculation calculation,
            PayslipRepository payslips,
            RunHistory history,
            RuleVersions rules,
            AppUserRepository users,
            Comparisons comparisons,
            PayInputs inputs,
            CorrectionSummaries corrections,
            Clock clock) {
        this.runs = runs;
        this.readiness = readiness;
        this.calculation = calculation;
        this.payslips = payslips;
        this.history = history;
        this.rules = rules;
        this.users = users;
        this.comparisons = comparisons;
        this.inputs = inputs;
        this.corrections = corrections;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RunRow> list() {
        return runs.findAllByKindOrderByPeriodDesc(RunKind.REGULAR).stream()
                .map(this::row)
                .toList();
    }

    @Transactional(readOnly = true)
    public RunView get(String period) {
        return view(find(period));
    }

    /** Pays everyone in the run; refused while someone is not ready. */
    @Transactional
    public RunView calculate(String period, String username) {
        return calculate(period, username, Instant.now(clock));
    }

    /** The demo story replays past months at their own dates; the API always uses now. */
    @Transactional
    RunView calculate(String period, String username, Instant at) {
        PayrollRun run = find(period);
        if (run.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_APPROVED");
        }
        RuleVersion rules = ruleVersion(PayPeriod.parse(run.getPeriod()));
        calculation.calculate(run, rules, this.rules.idOf(rules.version()), at);
        history.record(
                run,
                Type.CALCULATED,
                username,
                at,
                Map.of("employees", payslips.countByRunId(run.getId())));
        return view(run);
    }

    /** Locks a calculated run: its payslips become final and its month can no longer change. */
    @Transactional
    public RunView approve(String period, String username) {
        return approve(period, username, Instant.now(clock));
    }

    @Transactional
    RunView approve(String period, String username, Instant at) {
        PayrollRun run = find(period);
        if (run.getStatus() != RunStatus.CALCULATED) {
            throw new ApiException(
                    HttpStatus.CONFLICT, run.isApproved() ? "RUN_APPROVED" : "RUN_NOT_CALCULATED");
        }
        run.approve(users.findByUsername(username).orElseThrow().getId(), at);
        history.record(run, Type.APPROVED, username, at, null);
        return view(run);
    }

    /** Every step of the run, newest first. */
    @Transactional(readOnly = true)
    public List<Event> events(String period) {
        return history.of(find(period));
    }

    /** US-16: why the total moved since last month. Null when there is no month before. */
    public RunChange changes(String period) {
        PayrollRun run = find(period);
        if (run.getStatus() == RunStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_CALCULATED");
        }
        return comparisons.ofRun(PayPeriod.parse(run.getPeriod())).orElse(null);
    }

    private PayrollRun find(String period) {
        return runs.findRegular(parse(period).toString())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
    }

    private RunView view(PayrollRun run) {
        PayPeriod p = PayPeriod.parse(run.getPeriod());
        List<Person> people = readiness.check(p);
        int ready = (int) people.stream().filter(x -> x.status() == Status.READY).count();
        return new RunView(
                run.getPeriod(),
                run.getStatus(),
                ruleVersion(p).version(),
                ready,
                people.size(),
                people,
                inputs.count(p),
                totals(run),
                run.getStatus() == RunStatus.DRAFT ? null : comparisons.ofRun(p).orElse(null),
                approval(run),
                corrections.of(run.getPeriod()));
    }

    private Approval approval(PayrollRun run) {
        if (run.getApprovedBy() == null) {
            return null;
        }
        AppUser by = users.findById(run.getApprovedBy()).orElseThrow();
        return new Approval(by.getFullName(), by.getFullNameAr(), run.getApprovedAt());
    }

    private Totals totals(PayrollRun run) {
        if (run.getStatus() == RunStatus.DRAFT) {
            return null;
        }
        RunTotals t = payslips.totals(run.getId());
        return new Totals(t.headcount(), text(t.gross()), text(t.net()), text(t.employerCost()));
    }

    private static String text(BigDecimal amount) {
        return Money.of(amount).toString();
    }

    /** Opens the run for a month; the month must have a rule version and no run yet. */
    @Transactional
    public RunView open(String period, String username) {
        return open(period, username, Instant.now(clock));
    }

    @Transactional
    RunView open(String period, String username, Instant at) {
        PayPeriod p = parse(period);
        if (runs.existsRegular(p.toString())) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_ALREADY_EXISTS");
        }
        ruleVersion(p);
        Long userId = users.findByUsername(username).orElseThrow().getId();
        PayrollRun run = runs.save(new PayrollRun(p.toString(), userId, at));
        history.record(run, Type.OPENED, username, at, null);
        return get(p.toString());
    }

    private RunRow row(PayrollRun run) {
        int toFix =
                run.isApproved()
                        ? 0
                        : (int)
                                readiness.check(PayPeriod.parse(run.getPeriod())).stream()
                                        .filter(x -> x.status() != Status.READY)
                                        .count();
        Totals totals = totals(run);
        return new RunRow(
                run.getPeriod(),
                run.getStatus(),
                run.getApprovedAt(),
                totals == null ? null : totals.net(),
                toFix,
                run.getPaidOn(),
                corrections.of(run.getPeriod()));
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
