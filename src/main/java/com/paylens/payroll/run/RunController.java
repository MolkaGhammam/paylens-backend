package com.paylens.payroll.run;

import com.paylens.payroll.run.RunHistory.Event;
import com.paylens.payroll.run.RunViews.OpenRun;
import com.paylens.payroll.run.RunViews.RunRow;
import com.paylens.payroll.run.RunViews.RunView;
import com.paylens.payslip.Comparisons.RunChange;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/runs")
class RunController {

    private final RunService service;

    RunController(RunService service) {
        this.service = service;
    }

    @GetMapping
    List<RunRow> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RunView open(@RequestBody OpenRun body, @AuthenticationPrincipal Jwt jwt) {
        return service.open(body.period(), jwt.getSubject());
    }

    @PostMapping("/{period}/calculate")
    RunView calculate(@PathVariable String period, @AuthenticationPrincipal Jwt jwt) {
        return service.calculate(period, jwt.getSubject());
    }

    @GetMapping("/{period}/events")
    List<Event> events(@PathVariable String period) {
        return service.events(period);
    }

    @GetMapping("/{period}/changes")
    RunChange changes(@PathVariable String period) {
        return service.changes(period);
    }

    @PostMapping("/{period}/approve")
    RunView approve(@PathVariable String period, @AuthenticationPrincipal Jwt jwt) {
        return service.approve(period, jwt.getSubject());
    }

    @GetMapping("/{period}")
    RunView get(@PathVariable String period) {
        return service.get(period);
    }
}
