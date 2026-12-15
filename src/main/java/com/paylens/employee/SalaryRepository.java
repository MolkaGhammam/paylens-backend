package com.paylens.employee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalaryRepository extends JpaRepository<Salary, Long> {

    List<Salary> findAllByOrderByValidFromDesc();

    List<Salary> findByEmployeeIdOrderByValidFromDesc(Long employeeId);

    Optional<Salary> findByEmployeeIdAndValidFrom(Long employeeId, LocalDate validFrom);
}
