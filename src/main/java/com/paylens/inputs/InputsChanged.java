package com.paylens.inputs;

import java.time.Instant;

/** HR changed one input of a period: a calculated run of that period no longer holds. */
public record InputsChanged(
        String period, String employeeName, String item, String by, Instant at) {}
