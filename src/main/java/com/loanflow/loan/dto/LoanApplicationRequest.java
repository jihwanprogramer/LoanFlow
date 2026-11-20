package com.loanflow.loan.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoanApplicationRequest(
        @NotNull
        Long customerId,

        @NotNull
        @Min(1)
        @Max(999_999_999)
        Long requestedAmount,

        @NotNull
        @Min(1)
        @Max(600)
        Integer loanTermMonths,

        @NotBlank
        @Size(max = 500)
        String purpose
) {
}
