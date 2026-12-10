package com.loanflow.loan;

import com.jayway.jsonpath.JsonPath;
import com.loanflow.common.exception.InvalidStateException;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.dto.LoanReviewResultRequest;
import com.loanflow.loan.enums.ReviewResult;
import com.loanflow.loan.repository.LoanApplicationRepository;
import com.loanflow.loan.service.LoanApplicationService;
import com.loanflow.support.MysqlIntegrationTest;
import com.loanflow.support.MysqlItSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MySQL 8.0.41: illegal state transitions throw InvalidStateException and map to HTTP 409.
 */
@SpringBootTest
@AutoConfigureMockMvc
@MysqlIntegrationTest
class LoanApplicationMysqlStatePolicyIT extends MysqlItSupport {

    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanApplicationService loanApplicationService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private LoanApplicationRepository loanApplicationRepository;

    @BeforeEach
    void cleanDatabase() {
        loanApplicationRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("MySQL service: SUBMITTED에서 approve는 InvalidStateException")
    void approveFromSubmitted_throwsInvalidState() throws Exception {
        long applicationId = registerApplicationViaApi("8601011234567");

        assertThatThrownBy(() -> loanApplicationService.submitReviewResult(
                applicationId, new LoanReviewResultRequest(ReviewResult.APPROVED)))
                .isInstanceOf(InvalidStateException.class)
                .hasMessageContaining("Cannot approve from status: SUBMITTED");
        System.out.println("MYSQL_STATE_APPROVE_FROM_SUBMITTED=InvalidStateException");
    }

    @Test
    @DisplayName("MySQL HTTP: UNDER_REVIEW가 아닌 신청에 결과 등록 시 409")
    void resultOnSubmitted_returns409() throws Exception {
        long applicationId = registerApplicationViaApi("8601021234567");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"APPROVED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot approve from status: SUBMITTED"));
        System.out.println("MYSQL_HTTP_RESULT_ON_SUBMITTED=409");
    }

    @Test
    @DisplayName("MySQL HTTP: 이미 APPROVED인 신청에 결과 재등록 시 409")
    void resultOnAlreadyApproved_returns409() throws Exception {
        long applicationId = createUnderReviewApplication("8601031234567");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"APPROVED"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"REJECTED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot reject from status: APPROVED"));
        System.out.println("MYSQL_HTTP_RESULT_ON_APPROVED=409");
    }

    @Test
    @DisplayName("MySQL HTTP: CANCELLED 신청 startReview는 409")
    void startReviewOnCancelled_returns409() throws Exception {
        long applicationId = registerApplicationViaApi("8601041234567");

        mockMvc.perform(delete("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/loan-applications/{id}/review", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot start review from status: CANCELLED"));
        System.out.println("MYSQL_HTTP_REVIEW_ON_CANCELLED=409");
    }

    private long createUnderReviewApplication(String rrn) throws Exception {
        long applicationId = registerApplicationViaApi(rrn);
        mockMvc.perform(post("/api/loan-applications/{id}/review", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("UNDER_REVIEW"));
        return applicationId;
    }

    private long registerApplicationViaApi(String rrn) throws Exception {
        long customerId = registerCustomer("상태정책-" + rrn.substring(0, 6), rrn);
        MvcResult result = mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": %d,
                                  "requestedAmount": 2000000,
                                  "loanTermMonths": 12,
                                  "purpose": "상태정책"
                                }
                                """.formatted(customerId)))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private long registerCustomer(String name, String rrn) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "residentRegistrationNumber": "%s",
                                  "annualIncome": 45000000,
                                  "phoneNumber": "01033334444",
                                  "email": "%s@example.com"
                                }
                                """.formatted(name, rrn, rrn)))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
