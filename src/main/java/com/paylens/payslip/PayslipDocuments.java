package com.paylens.payslip;

import com.paylens.api.ApiException;
import com.paylens.company.Company;
import com.paylens.company.CompanyRepository;
import com.paylens.employee.Employee;
import com.paylens.money.Money;
import com.paylens.payslip.PayslipViews.CompanyInfo;
import com.paylens.payslip.PayslipViews.Detail;
import com.paylens.payslip.PayslipViews.Document;
import com.paylens.payslip.PayslipViews.EmployeeInfo;
import com.paylens.payslip.PayslipViews.Line;
import com.paylens.payslip.PayslipViews.PaidPayment;
import com.paylens.payslip.PayslipViews.Status;
import com.paylens.payslip.PayslipViews.VersionInfo;
import com.paylens.period.Today;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-23: the stored payslip as the document the frontend prints. Employees read their own. */
@Service
@Transactional(readOnly = true)
public class PayslipDocuments {

    private final PayslipService payslips;
    private final CompanyRepository companies;
    private final JdbcTemplate jdbc;

    PayslipDocuments(PayslipService payslips, CompanyRepository companies, JdbcTemplate jdbc) {
        this.payslips = payslips;
        this.companies = companies;
        this.jdbc = jdbc;
    }

    public Document mine(String username, String period, Integer version) {
        Employee me = payslips.employeeOf(username).orElseThrow(PayslipDocuments::notFound);
        Detail detail = payslips.mine(username, period, version);
        if (detail.status() != Status.APPROVED) {
            throw notFound();
        }
        Map<String, Object> stored =
                jdbc.queryForMap(
                        """
                        SELECT p.marital_status, p.children,
                               (SELECT t.rib FROM payment_transfer t
                                WHERE t.run_id = p.run_id AND t.employee_id = p.employee_id) AS paid_rib
                        FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                        WHERE r.period = ? AND p.employee_id = ? AND p.version = ?
                          AND (r.kind = 'REGULAR' OR r.status IN ('APPROVED', 'PAID'))
                        """,
                        period,
                        me.getId(),
                        detail.version());
        Company company = companies.findFirstByOrderByIdAsc().orElseThrow();
        List<VersionInfo> oldestFirst = detail.versions().reversed();
        return new Document(
                period,
                detail.version(),
                oldestFirst,
                replaces(detail, oldestFirst),
                new CompanyInfo(
                        company.getLegalName(),
                        company.getAddress(),
                        company.getCnssEmployerNumber(),
                        company.getTaxId()),
                new EmployeeInfo(
                        me.getNumber(),
                        me.fullName(),
                        me.getJobTitle(),
                        (String) stored.get("marital_status"),
                        ((Number) stored.get("children")).intValue(),
                        ribEnd((String) stored.get("paid_rib"), me.getRib())),
                detail.daysPaid(),
                detail.daysInPeriod(),
                detail.lines(),
                detail.gross(),
                totalEarnings(detail),
                totalDeductions(detail),
                detail.netPay(),
                detail.employerCost(),
                detail.payments().stream()
                        .filter(p -> p.paidOn() != null)
                        .map(p -> new PaidPayment(p.paidOn(), p.amount()))
                        .toList(),
                detail.ruleVersion(),
                detail.calculatedAt());
    }

    /** The day the version this one replaced was approved; null for the original. */
    private static LocalDate replaces(Detail detail, List<VersionInfo> oldestFirst) {
        if (detail.previousVersion() == null) {
            return null;
        }
        return oldestFirst.stream()
                .filter(v -> v.version() == detail.previousVersion())
                .findFirst()
                .map(v -> Today.dateOf(v.at()))
                .orElse(null);
    }

    /** The RIB the bank file used, else the one on record; never more than its last 4 digits. */
    private static String ribEnd(String used, String current) {
        String rib = used != null ? used : current;
        return rib == null ? null : rib.substring(rib.length() - 4);
    }

    /** The gross and the reimbursement: the earnings column of the printed table. */
    private static String totalEarnings(Detail detail) {
        return Money.of(detail.gross()).plus(sum(detail, "EXPENSE_REIMBURSEMENT")).toString();
    }

    /** CNSS, income tax, solidarity contribution and any salary advance. */
    private static String totalDeductions(Detail detail) {
        Money advance = sum(detail, "SALARY_ADVANCE");
        Money withheld =
                sum(detail, "CNSS_EMPLOYEE").plus(sum(detail, "IRPP")).plus(sum(detail, "CSS"));
        return withheld.plus(Money.ZERO.minus(advance)).toString();
    }

    private static Money sum(Detail detail, String code) {
        return detail.lines().stream()
                .filter(l -> l.code().equals(code))
                .map(Line::amount)
                .map(Money::of)
                .reduce(Money.ZERO, Money::plus);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PAYSLIP_NOT_FOUND");
    }
}
