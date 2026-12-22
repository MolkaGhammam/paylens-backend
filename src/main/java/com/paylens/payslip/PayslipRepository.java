package com.paylens.payslip;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PayslipRepository extends JpaRepository<Payslip, Long> {

    long countByRunId(Long runId);

    @Query(
            """
            select new com.paylens.payslip.RunTotals(count(p), coalesce(sum(p.gross), 0),
                coalesce(sum(p.net), 0), coalesce(sum(p.employerCost), 0))
            from Payslip p where p.runId = :runId""")
    RunTotals totals(Long runId);

    List<Payslip> findAllByRunId(Long runId);

    /** Lines go with their payslip (ON DELETE CASCADE). */
    @Modifying(flushAutomatically = true)
    @Query("delete from Payslip p where p.runId = :runId")
    void deleteByRunId(Long runId);
}
