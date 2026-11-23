package com.loanflow.loan.service;

import com.loanflow.common.exception.InvalidStateException;
import com.loanflow.common.exception.ResourceNotFoundException;
import com.loanflow.customer.entity.Customer;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.dto.LoanApplicationRequest;
import com.loanflow.loan.dto.LoanApplicationResponse;
import com.loanflow.loan.dto.LoanReviewResultRequest;
import com.loanflow.loan.entity.LoanApplication;
import com.loanflow.loan.enums.ApplicationStatus;
import com.loanflow.loan.enums.ReviewResult;
import com.loanflow.loan.repository.LoanApplicationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LoanApplicationServiceTest {

    private static final Long CUSTOMER_ID = 1L;
    private static final Long APPLICATION_ID = 10L;

    @Mock
    private LoanApplicationRepository loanApplicationRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private LoanApplicationService loanApplicationService;

    @Test
    @DisplayName("존재하는 고객으로 대출 신청을 등록하면 SUBMITTED 상태로 저장된다")
    void registerApplication_success_statusIsSubmitted() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplicationRequest request = new LoanApplicationRequest(
                CUSTOMER_ID, 10_000_000L, 36, "생활비");

        given(customerRepository.findById(CUSTOMER_ID)).willReturn(Optional.of(customer));
        given(loanApplicationRepository.save(any(LoanApplication.class))).willAnswer(invocation -> {
            LoanApplication application = invocation.getArgument(0);
            ReflectionTestUtils.setField(application, "id", APPLICATION_ID);
            ReflectionTestUtils.setField(application, "createdAt", LocalDateTime.of(2026, 1, 1, 10, 0));
            return application;
        });

        LoanApplicationResponse response = loanApplicationService.registerApplication(request);

        assertThat(response.id()).isEqualTo(APPLICATION_ID);
        assertThat(response.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(response.requestedAmount()).isEqualTo(10_000_000L);
        assertThat(response.loanTermMonths()).isEqualTo(36);
        assertThat(response.purpose()).isEqualTo("생활비");
        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        verify(loanApplicationRepository).save(any(LoanApplication.class));
    }

    @Test
    @DisplayName("존재하는 신청 ID로 단건 조회하면 주요 필드가 반환된다")
    void getApplication_success_returnsFields() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 5_000_000L, 24, "교육비", ApplicationStatus.SUBMITTED);

        given(loanApplicationRepository.findById(APPLICATION_ID)).willReturn(Optional.of(application));

        LoanApplicationResponse response = loanApplicationService.getApplication(APPLICATION_ID);

        assertThat(response.id()).isEqualTo(APPLICATION_ID);
        assertThat(response.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(response.requestedAmount()).isEqualTo(5_000_000L);
        assertThat(response.loanTermMonths()).isEqualTo(24);
        assertThat(response.purpose()).isEqualTo("교육비");
        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
        assertThat(response.createdAt()).isNotNull();
    }

    @Test
    @DisplayName("고객별 신청 목록 조회 시 해당 고객의 신청 목록을 반환한다")
    void getCustomerApplications_success_returnsList() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication first = createApplication(
                10L, customer, 3_000_000L, 12, "의료비", ApplicationStatus.SUBMITTED);
        LoanApplication second = createApplication(
                11L, customer, 7_000_000L, 48, "주택자금", ApplicationStatus.UNDER_REVIEW);

        given(customerRepository.existsById(CUSTOMER_ID)).willReturn(true);
        given(loanApplicationRepository.findByCustomerId(CUSTOMER_ID))
                .willReturn(List.of(first, second));

        List<LoanApplicationResponse> responses =
                loanApplicationService.getCustomerApplications(CUSTOMER_ID);

        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).id()).isEqualTo(10L);
        assertThat(responses.get(1).id()).isEqualTo(11L);
        assertThat(responses).allMatch(r -> r.customerId().equals(CUSTOMER_ID));
    }

    @Test
    @DisplayName("고객별 신청이 없으면 빈 목록을 반환한다")
    void getCustomerApplications_whenEmpty_returnsEmptyList() {
        given(customerRepository.existsById(CUSTOMER_ID)).willReturn(true);
        given(loanApplicationRepository.findByCustomerId(CUSTOMER_ID)).willReturn(List.of());

        List<LoanApplicationResponse> responses =
                loanApplicationService.getCustomerApplications(CUSTOMER_ID);

        assertThat(responses).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 고객으로 신청하면 ResourceNotFoundException이 발생한다")
    void registerApplication_whenCustomerMissing_throwsNotFound() {
        LoanApplicationRequest request = new LoanApplicationRequest(
                999L, 1_000_000L, 12, "기타");

        given(customerRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> loanApplicationService.registerApplication(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Customer")
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("존재하지 않는 신청을 조회하면 ResourceNotFoundException이 발생한다")
    void getApplication_whenMissing_throwsNotFound() {
        given(loanApplicationRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> loanApplicationService.getApplication(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("LoanApplication")
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("SUBMITTED 상태의 신청을 취소하면 CANCELLED가 된다")
    void cancelApplication_whenSubmitted_becomesCancelled() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 2_000_000L, 18, "차량구입", ApplicationStatus.SUBMITTED);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));
        given(loanApplicationRepository.save(any(LoanApplication.class))).willAnswer(invocation ->
                invocation.getArgument(0));

        LoanApplicationResponse response = loanApplicationService.cancelApplication(APPLICATION_ID);

        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        verify(loanApplicationRepository).save(application);
    }

    @Test
    @DisplayName("SUBMITTED가 아닌 신청을 취소하면 InvalidStateException이 발생한다")
    void cancelApplication_whenNotSubmitted_throwsInvalidState() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 2_000_000L, 18, "차량구입", ApplicationStatus.UNDER_REVIEW);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));

        assertThatThrownBy(() -> loanApplicationService.cancelApplication(APPLICATION_ID))
                .isInstanceOf(InvalidStateException.class)
                .hasMessageContaining("Cannot cancel");
    }

    @Test
    @DisplayName("UNDER_REVIEW 신청을 APPROVED로 처리하면 APPROVED가 된다")
    void submitReviewResult_approve_success() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.UNDER_REVIEW);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));
        given(loanApplicationRepository.save(any(LoanApplication.class))).willAnswer(invocation ->
                invocation.getArgument(0));

        LoanApplicationResponse response = loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.APPROVED));

        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.APPROVED);
        verify(loanApplicationRepository).save(application);
    }

    @Test
    @DisplayName("UNDER_REVIEW 신청을 REJECTED로 처리하면 REJECTED가 된다")
    void submitReviewResult_reject_success() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.UNDER_REVIEW);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));
        given(loanApplicationRepository.save(any(LoanApplication.class))).willAnswer(invocation ->
                invocation.getArgument(0));

        LoanApplicationResponse response = loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.REJECTED));

        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.REJECTED);
        verify(loanApplicationRepository).save(application);
    }

    @Test
    @DisplayName("UNDER_REVIEW 신청을 SUPPLEMENT_REQUESTED로 처리하면 SUPPLEMENT_REQUESTED가 된다")
    void submitReviewResult_supplementRequested_success() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.UNDER_REVIEW);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));
        given(loanApplicationRepository.save(any(LoanApplication.class))).willAnswer(invocation ->
                invocation.getArgument(0));

        LoanApplicationResponse response = loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.SUPPLEMENT_REQUESTED));

        assertThat(response.applicationStatus()).isEqualTo(ApplicationStatus.SUPPLEMENT_REQUESTED);
        verify(loanApplicationRepository).save(application);
    }

    @Test
    @DisplayName("존재하지 않는 신청에 결과를 등록하면 ResourceNotFoundException이 발생한다")
    void submitReviewResult_whenMissing_throwsNotFound() {
        given(loanApplicationRepository.findByIdForUpdate(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> loanApplicationService.submitReviewResult(
                999L, new LoanReviewResultRequest(ReviewResult.APPROVED)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("LoanApplication")
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("UNDER_REVIEW가 아닌 신청에 결과를 등록하면 InvalidStateException이 발생한다")
    void submitReviewResult_whenNotUnderReview_throwsInvalidState() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.SUBMITTED);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));

        assertThatThrownBy(() -> loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.APPROVED)))
                .isInstanceOf(InvalidStateException.class)
                .hasMessageContaining("Cannot approve");
    }

    @Test
    @DisplayName("이미 APPROVED인 신청에 결과를 다시 등록하면 InvalidStateException이 발생한다")
    void submitReviewResult_whenAlreadyApproved_throwsInvalidState() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.APPROVED);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));

        assertThatThrownBy(() -> loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.REJECTED)))
                .isInstanceOf(InvalidStateException.class)
                .hasMessageContaining("Cannot reject");
    }

    @Test
    @DisplayName("이미 REJECTED인 신청에 결과를 다시 등록하면 InvalidStateException이 발생한다")
    void submitReviewResult_whenAlreadyRejected_throwsInvalidState() {
        Customer customer = createCustomer(CUSTOMER_ID);
        LoanApplication application = createApplication(
                APPLICATION_ID, customer, 4_000_000L, 24, "사업자금", ApplicationStatus.REJECTED);

        given(loanApplicationRepository.findByIdForUpdate(APPLICATION_ID)).willReturn(Optional.of(application));

        assertThatThrownBy(() -> loanApplicationService.submitReviewResult(
                APPLICATION_ID, new LoanReviewResultRequest(ReviewResult.APPROVED)))
                .isInstanceOf(InvalidStateException.class)
                .hasMessageContaining("Cannot approve");
    }

    private Customer createCustomer(Long id) {
        Customer customer = new Customer(
                "테스트고객",
                "encrypted-value",
                "a".repeat(64),
                40_000_000L,
                "01011112222",
                "customer@example.com"
        );
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private LoanApplication createApplication(
            Long id,
            Customer customer,
            Long amount,
            Integer termMonths,
            String purpose,
            ApplicationStatus status) {
        LoanApplication application = new LoanApplication(customer, amount, termMonths, purpose);
        ReflectionTestUtils.setField(application, "id", id);
        ReflectionTestUtils.setField(application, "applicationStatus", status);
        ReflectionTestUtils.setField(application, "createdAt", LocalDateTime.of(2026, 2, 1, 12, 0));
        return application;
    }
}
