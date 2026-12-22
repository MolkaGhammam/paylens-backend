package com.paylens.inputs;

import com.paylens.correction.CorrectionEdits;
import com.paylens.inputs.InputViews.Item;
import com.paylens.inputs.InputViews.NewValue;
import com.paylens.inputs.InputViews.PeriodInputs;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Writes answer with the whole period, so the screen redraws from one response. */
@RestController
class InputController {

    private final PayInputs inputs;
    private final CorrectionEdits corrections;

    InputController(PayInputs inputs, CorrectionEdits corrections) {
        this.inputs = inputs;
        this.corrections = corrections;
    }

    @GetMapping("/api/pay-items")
    List<Item> items() {
        return inputs.items();
    }

    /** The first month no approved run covers: where HR enters inputs next. */
    @GetMapping("/api/periods/open")
    Map<String, String> open() {
        return Map.of("period", inputs.openPeriod().toString());
    }

    @GetMapping("/api/periods/{period}/inputs")
    PeriodInputs of(@PathVariable String period) {
        return corrections.withCorrection(inputs.of(period));
    }

    @PutMapping("/api/periods/{period}/inputs/{number}/{item}")
    PeriodInputs put(
            @PathVariable String period,
            @PathVariable String number,
            @PathVariable String item,
            @RequestBody NewValue body,
            @AuthenticationPrincipal Jwt jwt) {
        return inputs.put(period, number, item, body.value(), jwt.getSubject());
    }

    @DeleteMapping("/api/periods/{period}/inputs/{number}/{item}")
    PeriodInputs remove(
            @PathVariable String period,
            @PathVariable String number,
            @PathVariable String item,
            @AuthenticationPrincipal Jwt jwt) {
        return inputs.remove(period, number, item, jwt.getSubject());
    }
}
