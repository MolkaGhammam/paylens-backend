package com.paylens.payslip;

import com.paylens.payslip.PayslipViews.Detail;
import com.paylens.payslip.PayslipViews.Document;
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
    private final PayslipDocuments documents;

    PayslipController(PayslipService service, PayslipDocuments documents) {
        this.service = service;
        this.documents = documents;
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

    @GetMapping("/api/me/payslips/{period}/document")
    Document document(
            @PathVariable String period,
            @RequestParam(required = false) Integer version,
            @AuthenticationPrincipal Jwt jwt) {
        return documents.mine(jwt.getSubject(), period, version);
    }

    @GetMapping("/api/employees/{number}/payslips/{period}")
    Detail ofEmployee(
            @PathVariable String number,
            @PathVariable String period,
            @RequestParam(required = false) Integer version) {
        return service.ofEmployee(number, period, version);
    }
}
