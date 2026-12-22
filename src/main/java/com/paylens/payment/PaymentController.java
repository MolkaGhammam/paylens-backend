package com.paylens.payment;

import com.paylens.payment.PaymentService.WrittenFile;
import com.paylens.payment.PaymentViews.PaidOn;
import com.paylens.payment.PaymentViews.Payment;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Payroll only, through the /api/runs/** rule. */
@RestController
@RequestMapping({"/api/runs/{period}/payment", "/api/runs/{period}/corrections/{no}/payment"})
class PaymentController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final PaymentService service;

    PaymentController(PaymentService service) {
        this.service = service;
    }

    @GetMapping
    Payment get(@PathVariable String period, @PathVariable(required = false) Integer no) {
        return service.get(period, no);
    }

    @GetMapping("/file")
    ResponseEntity<byte[]> file(
            @PathVariable String period,
            @PathVariable(required = false) Integer no,
            @AuthenticationPrincipal Jwt jwt) {
        WrittenFile file = service.file(period, no, jwt.getSubject());
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.name()).build().toString())
                .body(file.content().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping
    Payment pay(
            @PathVariable String period,
            @PathVariable(required = false) Integer no,
            @RequestBody PaidOn body,
            @AuthenticationPrincipal Jwt jwt) {
        return service.pay(period, no, body.paidOn(), jwt.getSubject());
    }
}
