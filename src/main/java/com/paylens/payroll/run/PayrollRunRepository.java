package com.paylens.payroll.run;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Regular runs are looked up by month; corrections by month and number. */
public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {

    List<PayrollRun> findAllByKindOrderByPeriodDesc(RunKind kind);

    Optional<PayrollRun> findByPeriodAndKind(String period, RunKind kind);

    boolean existsByPeriodAndKind(String period, RunKind kind);

    List<PayrollRun> findAllByKindAndStatus(RunKind kind, RunStatus status);

    Optional<PayrollRun> findByPeriodAndKindAndCorrectionNo(
            String period, RunKind kind, Integer correctionNo);

    List<PayrollRun> findAllByPeriodAndKindOrderByCorrectionNo(String period, RunKind kind);

    default Optional<PayrollRun> findCorrection(String period, int number) {
        return findByPeriodAndKindAndCorrectionNo(period, RunKind.CORRECTION, number);
    }

    default List<PayrollRun> findCorrections(String period) {
        return findAllByPeriodAndKindOrderByCorrectionNo(period, RunKind.CORRECTION);
    }

    default Optional<PayrollRun> findRegular(String period) {
        return findByPeriodAndKind(period, RunKind.REGULAR);
    }

    default boolean existsRegular(String period) {
        return existsByPeriodAndKind(period, RunKind.REGULAR);
    }
}
