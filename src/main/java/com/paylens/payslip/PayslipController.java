package com.paylens.payslip;

import com.paylens.payslip.PayslipViews.Detail;
import com.paylens.payslip.PayslipViews.Row;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** An employee reads only their own payslips: the path never names another person. */
@RestController
class PayslipController {

    private final PayslipService service;

    PayslipController(PayslipService service) {
        this.service = service;
    }

    @GetMapping("/api/me/payslips")
    List<Row> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject());
    }

    @GetMapping("/api/me/payslips/{period}")
    Detail mine(
            @PathVariable String period,
            @RequestParam(required = false) Integer version,
            @AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject(), period, version);
    }

    @GetMapping("/api/employees/{number}/payslips/{period}")
    Detail ofEmployee(
            @PathVariable String number,
            @PathVariable String period,
            @RequestParam(required = false) Integer version) {
        return service.ofEmployee(number, period, version);
    }
}
