package com.loanflow.loan.dto;

import com.loanflow.loan.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record LoanApplicationResponse(
        Long id,
        Long customerId,
        Long requestedAmount,
        Integer loanTermMonths,
        String purpose,
        ApplicationStatus applicationStatus,
        LocalDateTime createdAt
) {
}
