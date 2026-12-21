package com.paylens.company;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "default_language", nullable = false, length = 2)
    private String defaultLanguage;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "legal_name")
    private String legalName;

    private String address;

    @Column(name = "cnss_employer_number")
    private String cnssEmployerNumber;

    @Column(name = "tax_id")
    private String taxId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 20)
    private String rib;

    protected Company() {}

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public String getCurrency() {
        return currency;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getAddress() {
        return address;
    }

    public String getCnssEmployerNumber() {
        return cnssEmployerNumber;
    }

    public String getTaxId() {
        return taxId;
    }

    public String getRib() {
        return rib;
    }
}
