package com.paylens.employee;

import com.paylens.period.PayPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "employee")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String number;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    @Column(name = "hire_date")
    private LocalDate hireDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    /** A head of household is married under Tunisian tax rules, so the UI only asks for that. */
    @Column(name = "marital_status")
    private String maritalStatus;

    @Column(name = "head_of_household")
    private boolean headOfHousehold;

    private Integer children;

    @Column(name = "job_title")
    private String jobTitle;

    /** Twenty digits with a valid key, or null until HR enters it. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 20)
    private String rib;

    protected Employee() {}

    Employee(String number, String fullName, LocalDate hireDate) {
        this.number = number;
        rename(fullName);
        this.hireDate = hireDate;
    }

    void rename(String fullName) {
        String[] parts = fullName.trim().split("\\s+", 2);
        this.firstName = parts[0];
        this.lastName = parts.length > 1 ? parts[1] : "";
    }

    void leavesOn(LocalDate endDate) {
        this.endDate = endDate;
    }

    void hiredOn(LocalDate hireDate) {
        this.hireDate = hireDate;
    }

    void setFamily(FamilySituation situation, Integer children) {
        this.maritalStatus =
                situation == null
                        ? null
                        : situation == FamilySituation.SINGLE ? "SINGLE" : "MARRIED";
        this.headOfHousehold = situation == FamilySituation.HEAD_OF_HOUSEHOLD;
        this.children = children;
    }

    void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle == null || jobTitle.isBlank() ? null : jobTitle.trim();
    }

    void setRib(String rib) {
        this.rib = rib;
    }

    public Long getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public String fullName() {
        return lastName.isEmpty() ? firstName : firstName + " " + lastName;
    }

    public LocalDate getHireDate() {
        return hireDate;
    }

    public boolean isActiveIn(PayPeriod period) {
        return !hireDate.isAfter(period.lastDay())
                && (endDate == null || !endDate.isBefore(period.firstDay()));
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public FamilySituation familySituation() {
        if (maritalStatus == null) {
            return null;
        }
        return headOfHousehold ? FamilySituation.HEAD_OF_HOUSEHOLD : FamilySituation.SINGLE;
    }

    public Integer getChildren() {
        return children;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public String getRib() {
        return rib;
    }
}
