package com.paylens.correction;

import com.paylens.correction.CorrectionViews.CorrectionView;
import com.paylens.correction.CorrectionViews.OpenCorrection;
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

/** Payroll only, through the /api/runs/** rule. */
@RestController
@RequestMapping("/api/runs/{period}/corrections")
class CorrectionController {

    private final Corrections service;

    CorrectionController(Corrections service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CorrectionView open(
            @PathVariable String period,
            @RequestBody OpenCorrection body,
            @AuthenticationPrincipal Jwt jwt) {
        return service.open(period, body.reason(), body.employeeIds(), jwt.getSubject());
    }

    @GetMapping("/{number}")
    CorrectionView get(@PathVariable String period, @PathVariable int number) {
        return service.get(period, number);
    }
}
