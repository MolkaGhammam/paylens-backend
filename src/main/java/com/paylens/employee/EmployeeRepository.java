package com.paylens.employee;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findAllByOrderByNumber();

    Optional<Employee> findByNumber(String number);

    boolean existsByNumber(String number);
}
