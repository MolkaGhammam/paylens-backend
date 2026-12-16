package com.paylens.payroll.run;

import com.paylens.auth.AppUser;
import com.paylens.auth.AppUserRepository;
import com.paylens.payroll.run.RunEvent.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Writes and reads a run's history. */
@Component
class RunHistory {

    /** code adds CALCULATED_AGAIN for every calculation after the first. */
    record Event(
            String code,
            String fullName,
            String fullNameAr,
            Instant at,
            Integer employees,
            Change change) {}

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
                            change(e.getDetail())));
        }
        Collections.reverse(result);
        return result;
    }

    private static Integer employees(Map<String, Object> detail) {
        return detail != null && detail.get("employees") instanceof Number n ? n.intValue() : null;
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
