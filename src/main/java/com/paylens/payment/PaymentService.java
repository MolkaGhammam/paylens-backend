package com.paylens.payment;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUserRepository;
import com.paylens.company.Company;
import com.paylens.company.CompanyRepository;
import com.paylens.payment.PaymentViews.BankFileInfo;
import com.paylens.payment.PaymentViews.Due;
import com.paylens.payment.PaymentViews.Payment;
import com.paylens.payment.PaymentViews.Person;
import com.paylens.payroll.run.PayrollRun;
import com.paylens.payroll.run.PayrollRunRepository;
import com.paylens.payroll.run.RunHistory;
import com.paylens.payroll.run.RunStatus;
import com.paylens.period.PayPeriod;
import com.paylens.period.Today;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-18: the bank file of an approved run, then the day the bank paid it. */
@Service
public class PaymentService {

    /** The bank file's name and its text. */
    public record WrittenFile(String name, String content) {}

    private final PayrollRunRepository runs;
    private final Transfers transfers;
    private final RunHistory history;
    private final CompanyRepository companies;
    private final AppUserRepository users;
    private final Today today;

    PaymentService(
            PayrollRunRepository runs,
            Transfers transfers,
            RunHistory history,
            CompanyRepository companies,
            AppUserRepository users,
            Today today) {
        this.runs = runs;
        this.transfers = transfers;
        this.history = history;
        this.companies = companies;
        this.users = users;
        this.today = today;
    }

    @Transactional(readOnly = true)
    public Payment get(String period, Integer correction) {
        return view(approvedRun(period, correction));
    }

    @Transactional
    public WrittenFile file(String period, Integer correction, String username) {
        return file(period, correction, username, today.now());
    }

    @Transactional
    WrittenFile file(String period, String username, Instant at) {
        return file(period, null, username, at);
    }

    /**
     * Writes the file and stores its transfers, replacing an earlier file. Once paid, the stored
     * transfers are given back as they are.
     */
    @Transactional
    WrittenFile file(String period, Integer correction, String username, Instant at) {
        PayrollRun run = approvedRun(period, correction);
        String name = BankFile.name(run.getPeriod(), run.getCorrectionNo());
        if (run.getStatus() == RunStatus.PAID) {
            return new WrittenFile(name, content(run, transfers.stored(run.getId())));
        }
        List<Due> dues = transfers.due(run.getId());
        List<Person> missing = missing(dues);
        if (!missing.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "RIB_MISSING", Map.of("employees", missing));
        }
        transfers.replace(run.getId(), dues);
        history.fileWritten(run, username, at, dues.size(), BankFile.total(dues));
        return new WrittenFile(name, content(run, dues));
    }

    @Transactional
    public Payment pay(String period, Integer correction, LocalDate paidOn, String username) {
        return pay(period, correction, paidOn, username, today.now());
    }

    @Transactional
    Payment pay(String period, LocalDate paidOn, String username, Instant at) {
        return pay(period, null, paidOn, username, at);
    }

    @Transactional
    Payment pay(String period, Integer correction, LocalDate paidOn, String username, Instant at) {
        PayrollRun run = approvedRun(period, correction);
        if (run.getStatus() == RunStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_ALREADY_PAID");
        }
        // A correction with nothing to pay still has its file written, with no transfer.
        if (history.lastFile(run).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_FILE_REQUIRED");
        }
        if (paidOn == null || paidOn.isBefore(approvedOn(run)) || paidOn.isAfter(today.date())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_DATE_INVALID");
        }
        run.pay(users.findByUsername(username).orElseThrow().getId(), paidOn, at);
        history.paid(run, username, at);
        return view(run);
    }

    private Payment view(PayrollRun run) {
        List<Due> stored = transfers.stored(run.getId());
        List<Due> shown = stored.isEmpty() ? transfers.due(run.getId()) : stored;
        Company company = companies.findFirstByOrderByIdAsc().orElseThrow();
        BankFileInfo file =
                history.lastFile(run)
                        .map(
                                at ->
                                        new BankFileInfo(
                                                BankFile.name(
                                                        run.getPeriod(), run.getCorrectionNo()),
                                                at))
                        .orElse(null);
        return new Payment(
                shown.size(),
                BankFile.total(shown),
                new PaymentViews.Company(company.getLegalName(), company.getRib()),
                run.getStatus() == RunStatus.PAID ? List.of() : missing(transfers.due(run.getId())),
                file,
                approvedOn(run),
                today.date(),
                run.getPaidOn());
    }

    private String content(PayrollRun run, List<Due> dues) {
        String companyRib = companies.findFirstByOrderByIdAsc().orElseThrow().getRib();
        return BankFile.write(run.getPeriod(), run.getCorrectionNo(), companyRib, dues);
    }

    private static List<Person> missing(List<Due> dues) {
        return dues.stream()
                .filter(d -> d.rib() == null)
                .map(d -> new Person(d.number(), d.fullName()))
                .toList();
    }

    private static LocalDate approvedOn(PayrollRun run) {
        return Today.dateOf(run.getApprovedAt());
    }

    private PayrollRun approvedRun(String period, Integer correction) {
        String month = parse(period);
        PayrollRun run =
                (correction == null
                                ? runs.findRegular(month)
                                : runs.findCorrection(month, correction))
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
        if (!run.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_APPROVED");
        }
        return run;
    }

    private static String parse(String period) {
        try {
            return PayPeriod.parse(period).toString();
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
    }
}
