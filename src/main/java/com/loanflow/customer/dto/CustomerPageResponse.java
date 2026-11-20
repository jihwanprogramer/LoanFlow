package com.loanflow.customer.dto;

import java.util.List;

public record CustomerPageResponse(
        List<CustomerResponse> content,
        long totalElements,
        int page,
        int size
) {
}
