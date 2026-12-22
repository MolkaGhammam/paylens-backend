package com.paylens.payroll.run;

import com.paylens.auth.AppUser;
import com.paylens.auth.AppUserRepository;
import com.paylens.payroll.run.RunEvent.Type;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Writes and reads a run's history. */
@Component
public class RunHistory {

    /** code adds CALCULATED_AGAIN for every calculation after the first. */
    record Event(
            String code,
            String fullName,
            String fullNameAr,
            Instant at,
            Integer employees,
            Change change,
            Payment payment,
            Integer correction,
            String reason) {}

    /** A bank file's count and total, or the date a run was paid. */
    record Payment(Integer transfers, String total, LocalDate paidOn) {}

    /**
     * from and to are set only when a salary change sent the run back to draft; item only when an
     * input did.
     */
    record Change(String employeeName, String from, String to, String item) {}

    private final RunEventRepository events;
    private final AppUserRepository users;
    private final PayrollRunRepository runs;

    RunHistory(RunEventRepository events, AppUserRepository users, PayrollRunRepository runs) {
        this.events = events;
        this.users = users;
        this.runs = runs;
    }

    public void correctionOpened(
            PayrollRun correction, String username, Instant at, int employees) {
        record(
                correction,
                Type.CORRECTION_OPENED,
                username,
                at,
                Map.of("employees", employees, "reason", correction.getReason()));
    }

    public void fileWritten(
            PayrollRun run, String username, Instant at, int transfers, String total) {
        record(
                run,
                Type.PAYMENT_FILE_CREATED,
                username,
                at,
                Map.of("transfers", transfers, "total", total));
    }

    /** from and to are the corrected input before and after, formatted; null when absent. */
    public void correctionInputChanged(
            PayrollRun correction,
            String username,
            Instant at,
            String employeeName,
            String item,
            String from,
            String to) {
        Map<String, Object> detail = new HashMap<>();
        detail.put("employeeName", employeeName);
        detail.put("item", item);
        detail.put("from", from);
        detail.put("to", to);
        record(correction, Type.CORRECTION_INPUTS_CHANGED, username, at, detail);
    }

    public void calculated(PayrollRun run, String username, Instant at, int employees) {
        record(run, Type.CALCULATED, username, at, Map.of("employees", employees));
    }

    public void approved(PayrollRun run, String username, Instant at) {
        record(run, Type.APPROVED, username, at, null);
    }

    public void paid(PayrollRun run, String username, Instant at) {
        record(run, Type.PAID, username, at, Map.of("paidOn", run.getPaidOn().toString()));
    }

    /** The newest bank file of a run: when it was written. */
    public Optional<Instant> lastFile(PayrollRun run) {
        return events.findByRunIdOrderByIdAsc(run.getId()).stream()
                .filter(e -> e.getType() == Type.PAYMENT_FILE_CREATED)
                .map(RunEvent::getAt)
                .reduce((first, second) -> second);
    }

    void record(
            PayrollRun run, Type type, String username, Instant at, Map<String, Object> detail) {
        Long userId = users.findByUsername(username).orElseThrow().getId();
        events.save(new RunEvent(run.getId(), type, userId, at, detail));
    }

    /**
     * Newest first, as the history screen reads it. Rows are written in the order things happen. A
     * month's history also holds the steps of its corrections.
     */
    List<Event> of(PayrollRun run) {
        Map<Long, Integer> numbers = new HashMap<>();
        numbers.put(run.getId(), run.getCorrectionNo());
        if (run.getKind() == RunKind.REGULAR) {
            runs.findCorrections(run.getPeriod())
                    .forEach(c -> numbers.put(c.getId(), c.getCorrectionNo()));
        }
        List<RunEvent> oldestFirst = events.findByRunIdInOrderByIdAsc(numbers.keySet());
        Map<Long, AppUser> byId =
                users.findAllById(oldestFirst.stream().map(RunEvent::getUserId).toList()).stream()
                        .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        List<Event> result = new ArrayList<>();
        Set<Long> calculatedBefore = new HashSet<>();
        for (RunEvent e : oldestFirst) {
            String code = e.getType().name();
            if (e.getType() == Type.CALCULATED && !calculatedBefore.add(e.getRunId())) {
                code = "CALCULATED_AGAIN";
            }
            AppUser by = byId.get(e.getUserId());
            result.add(
                    new Event(
                            code,
                            by.getFullName(),
                            by.getFullNameAr(),
                            e.getAt(),
                            employees(e.getDetail()),
                            change(e.getDetail()),
                            payment(e.getDetail()),
                            numbers.get(e.getRunId()),
                            e.getDetail() == null ? null : (String) e.getDetail().get("reason")));
        }
        Collections.reverse(result);
        return result;
    }

    private static Integer employees(Map<String, Object> detail) {
        return detail != null && detail.get("employees") instanceof Number n ? n.intValue() : null;
    }

    private static Payment payment(Map<String, Object> detail) {
        if (detail == null || !(detail.containsKey("total") || detail.containsKey("paidOn"))) {
            return null;
        }
        Object paidOn = detail.get("paidOn");
        return new Payment(
                detail.get("transfers") instanceof Number n ? n.intValue() : null,
                (String) detail.get("total"),
                paidOn == null ? null : LocalDate.parse((String) paidOn));
    }

    private static Change change(Map<String, Object> detail) {
        if (detail == null || detail.get("employeeName") == null) {
            return null;
        }
        return new Change(
                (String) detail.get("employeeName"),
                (String) detail.get("from"),
                (String) detail.get("to"),
                (String) detail.get("item"));
    }
}
