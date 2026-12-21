package com.paylens.payroll.run;

import com.paylens.auth.AppUser;
import com.paylens.auth.AppUserRepository;
import com.paylens.payroll.run.RunEvent.Type;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
            Payment payment) {}

    /** A bank file's count and total, or the date a run was paid. */
    record Payment(Integer transfers, String total, LocalDate paidOn) {}

    /**
     * from and to are set only when a salary change sent the run back to draft; item only when an
     * input did.
     */
    record Change(String employeeName, String from, String to, String item) {}

    private final RunEventRepository events;
    private final AppUserRepository users;

    RunHistory(RunEventRepository events, AppUserRepository users) {
        this.events = events;
        this.users = users;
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
     * Newest first, as the history screen reads it. Rows are written in the order things happen.
     */
    List<Event> of(PayrollRun run) {
        List<RunEvent> oldestFirst = events.findByRunIdOrderByIdAsc(run.getId());
        Map<Long, AppUser> byId =
                users.findAllById(oldestFirst.stream().map(RunEvent::getUserId).toList()).stream()
                        .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        List<Event> result = new ArrayList<>();
        boolean calculatedBefore = false;
        for (RunEvent e : oldestFirst) {
            String code = e.getType().name();
            if (e.getType() == Type.CALCULATED) {
                code = calculatedBefore ? "CALCULATED_AGAIN" : code;
                calculatedBefore = true;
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
                            payment(e.getDetail())));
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
