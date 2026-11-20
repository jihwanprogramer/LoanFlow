package com.loanflow.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Pattern(regexp = "\\d{13}")
        String residentRegistrationNumber,

        @NotNull
        @Min(0)
        @Max(9_999_999_999L)
        Long annualIncome,

        @NotBlank
        @Pattern(regexp = "\\d{10,11}")
        String phoneNumber,

        @NotBlank
        @Email
        String email
) {
}
