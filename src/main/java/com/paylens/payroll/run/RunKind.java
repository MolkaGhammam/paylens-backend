package com.paylens.payroll.run;

/** A month has one regular run; a correction re-pays some employees of an approved month. */
public enum RunKind {
    REGULAR,
    CORRECTION
}
