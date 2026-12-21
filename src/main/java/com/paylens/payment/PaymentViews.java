package com.paylens.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What the pay card reads. Amounts are 3-decimal strings. Payroll never gets an employee's RIB. */
final class PaymentViews {

    private PaymentViews() {}

    /**
     * transfers and total come from the stored transfers once a file is written, else from what is
     * due now. file is null until a bank file is written, paidOn until the run is paid.
     */
    record Payment(
            int transfers,
            String total,
            Company company,
            List<Person> missing,
            BankFileInfo file,
            LocalDate approvedOn,
            LocalDate today,
            LocalDate paidOn) {}

    record Company(String name, String rib) {}

    record Person(String number, String fullName) {}

    record BankFileInfo(String name, Instant at) {}

    record PaidOn(LocalDate paidOn) {}

    /** One line of the bank file: rib is null while the employee has no bank account. */
    record Due(long employeeId, String number, String fullName, String rib, BigDecimal amount) {}
}
