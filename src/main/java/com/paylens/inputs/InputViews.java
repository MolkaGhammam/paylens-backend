package com.paylens.inputs;

import com.paylens.payroll.run.RunStatus;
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

    /** correction is the month's open correction, if there is one. */
    public record PeriodInputs(
            String period, boolean locked, List<Row> employees, CorrectionInputs correction) {}

    /** The inputs HR may change in a correction; reason is for payroll and HR only. */
    public record CorrectionInputs(
            int number, RunStatus status, String reason, List<CorrectionRow> employees) {}

    public record CorrectionRow(String number, String fullName, List<CorrectedInput> inputs) {}

    /**
     * was is the approved value, value the corrected one; either is null when the item is absent.
     */
    public record CorrectedInput(String itemCode, String value, String was) {}

    public record NewValue(String value) {}
}
