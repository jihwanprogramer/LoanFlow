package com.loanflow.loan.service;

import com.loanflow.common.exception.ResourceNotFoundException;
import com.loanflow.customer.entity.Customer;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.dto.LoanApplicationRequest;
import com.loanflow.loan.dto.LoanApplicationResponse;
import com.loanflow.loan.dto.LoanReviewResultRequest;
import com.loanflow.loan.entity.LoanApplication;
import com.loanflow.loan.repository.LoanApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class LoanApplicationService {

    private final LoanApplicationRepository loanApplicationRepository;
    private final CustomerRepository customerRepository;

    public LoanApplicationService(
            LoanApplicationRepository loanApplicationRepository,
            CustomerRepository customerRepository) {
        this.loanApplicationRepository = loanApplicationRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional
    public LoanApplicationResponse registerApplication(LoanApplicationRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer", request.customerId()));

        LoanApplication application = new LoanApplication(
                customer,
                request.requestedAmount(),
                request.loanTermMonths(),
                request.purpose()
        );

        LoanApplication saved = loanApplicationRepository.save(application);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public LoanApplicationResponse getApplication(Long applicationId) {
        LoanApplication application = findApplication(applicationId);
        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public List<LoanApplicationResponse> getCustomerApplications(Long customerId) {
        if (!customerRepository.existsById(customerId)) {
            throw new ResourceNotFoundException("Customer", customerId);
        }

        return loanApplicationRepository.findByCustomerId(customerId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public LoanApplicationResponse cancelApplication(Long applicationId) {
        LoanApplication application = findApplicationForUpdate(applicationId);
        application.cancel();
        LoanApplication saved = loanApplicationRepository.save(application);
        return toResponse(saved);
    }

    @Transactional
    public LoanApplicationResponse startReview(Long applicationId) {
        LoanApplication application = findApplicationForUpdate(applicationId);
        application.startReview();
        LoanApplication saved = loanApplicationRepository.save(application);
        return toResponse(saved);
    }

    @Transactional
    public LoanApplicationResponse submitReviewResult(
            Long applicationId,
            LoanReviewResultRequest request) {
        LoanApplication application = findApplicationForUpdate(applicationId);
        switch (request.result()) {
            case APPROVED -> application.approve();
            case REJECTED -> application.reject();
            case SUPPLEMENT_REQUESTED -> application.requestSupplement();
        }
        LoanApplication saved = loanApplicationRepository.save(application);
        return toResponse(saved);
    }

    private LoanApplication findApplication(Long applicationId) {
        return loanApplicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("LoanApplication", applicationId));
    }

    private LoanApplication findApplicationForUpdate(Long applicationId) {
        return loanApplicationRepository.findByIdForUpdate(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("LoanApplication", applicationId));
    }

    private LoanApplicationResponse toResponse(LoanApplication application) {
        return new LoanApplicationResponse(
                application.getId(),
                application.getCustomer().getId(),
                application.getRequestedAmount(),
                application.getLoanTermMonths(),
                application.getPurpose(),
                application.getApplicationStatus(),
                application.getCreatedAt()
        );
    }
}
