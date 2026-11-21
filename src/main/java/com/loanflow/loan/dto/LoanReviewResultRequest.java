package com.loanflow.loan.dto;

import com.loanflow.loan.enums.ReviewResult;
import jakarta.validation.constraints.NotNull;

public record LoanReviewResultRequest(
        @NotNull
        ReviewResult result
) {
}
