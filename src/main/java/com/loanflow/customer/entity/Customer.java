package com.loanflow.customer.entity;

import com.loanflow.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customer")
public class Customer extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 512)
    private String residentRegistrationNumberEncrypted;

    @Column(nullable = false, unique = true, length = 64)
    private String residentRegistrationNumberHmac;

    @Column(nullable = false)
    private Long annualIncome;

    @Column(nullable = false, length = 11)
    private String phoneNumber;

    @Column(nullable = false)
    private String email;

    protected Customer() {
    }

    public Customer(
            String name,
            String residentRegistrationNumberEncrypted,
            String residentRegistrationNumberHmac,
            Long annualIncome,
            String phoneNumber,
            String email) {
        this.name = name;
        this.residentRegistrationNumberEncrypted = residentRegistrationNumberEncrypted;
        this.residentRegistrationNumberHmac = residentRegistrationNumberHmac;
        this.annualIncome = annualIncome;
        this.phoneNumber = phoneNumber;
        this.email = email;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getResidentRegistrationNumberEncrypted() {
        return residentRegistrationNumberEncrypted;
    }

    public String getResidentRegistrationNumberHmac() {
        return residentRegistrationNumberHmac;
    }

    public Long getAnnualIncome() {
        return annualIncome;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getEmail() {
        return email;
    }
}
