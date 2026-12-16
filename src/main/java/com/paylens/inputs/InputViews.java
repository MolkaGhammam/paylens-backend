package com.paylens.inputs;

import java.time.LocalDate;
import java.util.List;

/** What the Monthly inputs screen reads. Values are strings: no float touches an amount. */
public final class InputViews {

    private InputViews() {}

    public record Item(String code, String section, String unit) {}

    public record Input(String itemCode, String value) {}

    /** joinedOn and leavesOn are set only when the date falls in the period. */
    public record Row(
            String number,
            String fullName,
            LocalDate joinedOn,
            LocalDate leavesOn,
            List<Input> inputs) {}

    public record PeriodInputs(String period, boolean locked, List<Row> employees) {}

    record NewValue(String value) {}
}
