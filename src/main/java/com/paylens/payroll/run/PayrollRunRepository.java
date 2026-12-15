package com.paylens.payroll.run;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {

    List<PayrollRun> findAllByOrderByPeriodDesc();

    Optional<PayrollRun> findByPeriod(String period);

    boolean existsByPeriod(String period);

    List<PayrollRun> findAllByStatus(RunStatus status);
}
