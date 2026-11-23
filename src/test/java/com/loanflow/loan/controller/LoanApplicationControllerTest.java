package com.loanflow.loan.controller;

import com.loanflow.common.exception.InvalidStateException;
import com.loanflow.common.exception.ResourceNotFoundException;
import com.loanflow.loan.dto.LoanApplicationResponse;
import com.loanflow.loan.enums.ApplicationStatus;
import com.loanflow.loan.service.LoanApplicationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoanApplicationControllerTest {

    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanApplicationService loanApplicationService;

    @Test
    @DisplayName("대출 신청 등록 성공 시 201과 LoanApplicationResponse JSON을 반환한다")
    void registerApplication_success_returns201() throws Exception {
        given(loanApplicationService.registerApplication(any()))
                .willReturn(sampleApplication(10L, ApplicationStatus.SUBMITTED));

        mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 1,
                                  "requestedAmount": 10000000,
                                  "loanTermMonths": 36,
                                  "purpose": "생활비"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.customerId").value(1))
                .andExpect(jsonPath("$.requestedAmount").value(10000000))
                .andExpect(jsonPath("$.loanTermMonths").value(36))
                .andExpect(jsonPath("$.purpose").value("생활비"))
                .andExpect(jsonPath("$.applicationStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("대출 신청 등록 검증 실패 시 400을 반환한다")
    void registerApplication_validationFailure_returns400() throws Exception {
        mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": null,
                                  "requestedAmount": 0,
                                  "loanTermMonths": 0,
                                  "purpose": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    @DisplayName("존재하지 않는 고객으로 신청하면 404를 반환한다")
    void registerApplication_missingCustomer_returns404() throws Exception {
        given(loanApplicationService.registerApplication(any()))
                .willThrow(new ResourceNotFoundException("Customer", 999L));

        mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 999,
                                  "requestedAmount": 1000000,
                                  "loanTermMonths": 12,
                                  "purpose": "기타"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Customer with id 999 not found"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications"));
    }

    @Test
    @DisplayName("대출 신청 단건 조회 성공 시 200을 반환한다")
    void getApplication_success_returns200() throws Exception {
        given(loanApplicationService.getApplication(10L))
                .willReturn(sampleApplication(10L, ApplicationStatus.SUBMITTED));

        mockMvc.perform(get("/api/loan-applications/10")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.applicationStatus").value("SUBMITTED"));
    }

    @Test
    @DisplayName("존재하지 않는 신청 조회 시 404를 반환한다")
    void getApplication_missing_returns404() throws Exception {
        given(loanApplicationService.getApplication(999L))
                .willThrow(new ResourceNotFoundException("LoanApplication", 999L));

        mockMvc.perform(get("/api/loan-applications/999")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("LoanApplication with id 999 not found"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications/999"));
    }

    @Test
    @DisplayName("고객별 신청 목록 조회 성공 시 200과 배열 JSON을 반환한다")
    void getCustomerApplications_success_returns200() throws Exception {
        given(loanApplicationService.getCustomerApplications(1L))
                .willReturn(List.of(sampleApplication(10L, ApplicationStatus.SUBMITTED)));

        mockMvc.perform(get("/api/customers/1/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].customerId").value(1));
    }

    @Test
    @DisplayName("대출 신청 취소 성공 시 200과 CANCELLED를 반환한다")
    void cancelApplication_success_returns200() throws Exception {
        given(loanApplicationService.cancelApplication(10L))
                .willReturn(sampleApplication(10L, ApplicationStatus.CANCELLED));

        mockMvc.perform(delete("/api/loan-applications/10")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("CANCELLED"));
    }

    @Test
    @DisplayName("취소할 수 없는 상태면 409를 반환한다")
    void cancelApplication_invalidState_returns409() throws Exception {
        given(loanApplicationService.cancelApplication(10L))
                .willThrow(new InvalidStateException("Cannot cancel from status: UNDER_REVIEW"));

        mockMvc.perform(delete("/api/loan-applications/10")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot cancel from status: UNDER_REVIEW"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications/10"));
    }

    @Test
    @DisplayName("심사 시작 성공 시 200과 UNDER_REVIEW를 반환한다")
    void startReview_success_returns200() throws Exception {
        given(loanApplicationService.startReview(10L))
                .willReturn(sampleApplication(10L, ApplicationStatus.UNDER_REVIEW));

        mockMvc.perform(post("/api/loan-applications/10/review")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("UNDER_REVIEW"));
    }

    @Test
    @DisplayName("심사를 시작할 수 없는 상태면 409를 반환한다")
    void startReview_invalidState_returns409() throws Exception {
        given(loanApplicationService.startReview(10L))
                .willThrow(new InvalidStateException("Cannot start review from status: APPROVED"));

        mockMvc.perform(post("/api/loan-applications/10/review")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot start review from status: APPROVED"));
    }

    @Test
    @DisplayName("심사 결과 APPROVED 성공 시 200을 반환한다")
    void submitReviewResult_approve_returns200() throws Exception {
        given(loanApplicationService.submitReviewResult(eq(10L), any()))
                .willReturn(sampleApplication(10L, ApplicationStatus.APPROVED));

        mockMvc.perform(post("/api/loan-applications/10/result")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("APPROVED"));
    }

    @Test
    @DisplayName("심사 결과 요청에 result가 없으면 400을 반환한다")
    void submitReviewResult_missingResult_returns400() throws Exception {
        mockMvc.perform(post("/api/loan-applications/10/result")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("result"));
    }

    @Test
    @DisplayName("허용되지 않은 result 값은 400을 반환한다")
    void submitReviewResult_invalidEnum_returns400() throws Exception {
        mockMvc.perform(post("/api/loan-applications/10/result")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"SUBMITTED"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications/10/result"));
    }

    @Test
    @DisplayName("존재하지 않는 신청에 결과 등록 시 404를 반환한다")
    void submitReviewResult_missing_returns404() throws Exception {
        given(loanApplicationService.submitReviewResult(eq(999L), any()))
                .willThrow(new ResourceNotFoundException("LoanApplication", 999L));

        mockMvc.perform(post("/api/loan-applications/999/result")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"REJECTED"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("LoanApplication with id 999 not found"));
    }

    @Test
    @DisplayName("UNDER_REVIEW가 아닌 신청에 결과 등록 시 409를 반환한다")
    void submitReviewResult_invalidState_returns409() throws Exception {
        given(loanApplicationService.submitReviewResult(eq(10L), any()))
                .willThrow(new InvalidStateException("Cannot reject from status: APPROVED"));

        mockMvc.perform(post("/api/loan-applications/10/result")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"REJECTED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot reject from status: APPROVED"))
                .andExpect(jsonPath("$.path").value("/api/loan-applications/10/result"));
    }

    private static LoanApplicationResponse sampleApplication(Long id, ApplicationStatus status) {
        return new LoanApplicationResponse(
                id,
                1L,
                10_000_000L,
                36,
                "생활비",
                status,
                LocalDateTime.of(2026, 3, 1, 12, 0)
        );
    }
}
