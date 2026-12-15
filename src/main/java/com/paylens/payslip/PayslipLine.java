package com.paylens.payslip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Map;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "payslip_line")
public class PayslipLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payslip_id")
    private Long payslipId;

    private int position;

    private String code;

    private String section;

    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> inputs;

    protected PayslipLine() {}

    public PayslipLine(
            Long payslipId,
            int position,
            String code,
            String section,
            BigDecimal amount,
            Map<String, Object> inputs) {
        this.payslipId = payslipId;
        this.position = position;
        this.code = code;
        this.section = section;
        this.amount = amount;
        this.inputs = inputs;
    }
}
