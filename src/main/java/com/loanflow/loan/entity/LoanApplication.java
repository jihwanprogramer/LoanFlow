package com.loanflow.loan.entity;

import com.loanflow.common.entity.BaseEntity;
import com.loanflow.common.exception.InvalidStateException;
import com.loanflow.customer.entity.Customer;
import com.loanflow.loan.enums.ApplicationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "loan_application")
public class LoanApplication extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(nullable = false)
    private Long requestedAmount;

    @Column(nullable = false)
    private Integer loanTermMonths;

    @Column(nullable = false, length = 500)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApplicationStatus applicationStatus;

    protected LoanApplication() {
    }

    public LoanApplication(
            Customer customer,
            Long requestedAmount,
            Integer loanTermMonths,
            String purpose) {
        this.customer = customer;
        this.requestedAmount = requestedAmount;
        this.loanTermMonths = loanTermMonths;
        this.purpose = purpose;
        this.applicationStatus = ApplicationStatus.SUBMITTED;
    }

    public void startReview() {
        if (applicationStatus != ApplicationStatus.SUBMITTED
                && applicationStatus != ApplicationStatus.SUPPLEMENT_REQUESTED) {
            throw new InvalidStateException(
                    "Cannot start review from status: " + applicationStatus);
        }
        this.applicationStatus = ApplicationStatus.UNDER_REVIEW;
    }

    public void approve() {
        if (applicationStatus != ApplicationStatus.UNDER_REVIEW) {
            throw new InvalidStateException(
                    "Cannot approve from status: " + applicationStatus);
        }
        this.applicationStatus = ApplicationStatus.APPROVED;
    }

    public void reject() {
        if (applicationStatus != ApplicationStatus.UNDER_REVIEW) {
            throw new InvalidStateException(
                    "Cannot reject from status: " + applicationStatus);
        }
        this.applicationStatus = ApplicationStatus.REJECTED;
    }

    public void requestSupplement() {
        if (applicationStatus != ApplicationStatus.UNDER_REVIEW) {
            throw new InvalidStateException(
                    "Cannot request supplement from status: " + applicationStatus);
        }
        this.applicationStatus = ApplicationStatus.SUPPLEMENT_REQUESTED;
    }

    public void cancel() {
        if (applicationStatus != ApplicationStatus.SUBMITTED) {
            throw new InvalidStateException(
                    "Cannot cancel from status: " + applicationStatus);
        }
        this.applicationStatus = ApplicationStatus.CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public Long getRequestedAmount() {
        return requestedAmount;
    }

    public Integer getLoanTermMonths() {
        return loanTermMonths;
    }

    public String getPurpose() {
        return purpose;
    }

    public ApplicationStatus getApplicationStatus() {
        return applicationStatus;
    }
}
