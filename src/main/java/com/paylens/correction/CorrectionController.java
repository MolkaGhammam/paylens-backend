package com.paylens.correction;

import com.paylens.correction.CorrectionViews.CorrectionView;
import com.paylens.correction.CorrectionViews.OpenCorrection;
import com.paylens.inputs.InputViews.NewValue;
import com.paylens.inputs.InputViews.PeriodInputs;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Payroll only, through the /api/runs/** rule. */
@RestController
@RequestMapping("/api/runs/{period}/corrections")
class CorrectionController {

    private final Corrections service;
    private final CorrectionEdits edits;

    CorrectionController(Corrections service, CorrectionEdits edits) {
        this.service = service;
        this.edits = edits;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CorrectionView open(
            @PathVariable String period,
            @RequestBody OpenCorrection body,
            @AuthenticationPrincipal Jwt jwt) {
        return service.open(period, body.reason(), body.employeeIds(), jwt.getSubject());
    }

    /** HR only: the rule in SecurityConfig sits before the payroll rule for /api/runs/**. */
    @PutMapping("/{number}/inputs/{employee}/{item}")
    PeriodInputs put(
            @PathVariable String period,
            @PathVariable int number,
            @PathVariable String employee,
            @PathVariable String item,
            @RequestBody NewValue body,
            @AuthenticationPrincipal Jwt jwt) {
        return edits.put(period, number, employee, item, body.value(), jwt.getSubject());
    }

    @DeleteMapping("/{number}/inputs/{employee}/{item}")
    PeriodInputs remove(
            @PathVariable String period,
            @PathVariable int number,
            @PathVariable String employee,
            @PathVariable String item,
            @AuthenticationPrincipal Jwt jwt) {
        return edits.remove(period, number, employee, item, jwt.getSubject());
    }

    @PostMapping("/{number}/calculate")
    CorrectionView calculate(
            @PathVariable String period,
            @PathVariable int number,
            @AuthenticationPrincipal Jwt jwt) {
        return service.calculate(period, number, jwt.getSubject());
    }

    @PostMapping("/{number}/approve")
    CorrectionView approve(
            @PathVariable String period,
            @PathVariable int number,
            @AuthenticationPrincipal Jwt jwt) {
        return service.approve(period, number, jwt.getSubject());
    }

    @GetMapping("/{number}")
    CorrectionView get(@PathVariable String period, @PathVariable int number) {
        return service.get(period, number);
    }
}
