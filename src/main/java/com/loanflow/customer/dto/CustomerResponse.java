package com.loanflow.customer.dto;

import java.time.LocalDateTime;

public record CustomerResponse(
        Long id,
        String name,
        String residentRegistrationNumber,
        Long annualIncome,
        String phoneNumber,
        String email,
        LocalDateTime createdAt
) {
}
