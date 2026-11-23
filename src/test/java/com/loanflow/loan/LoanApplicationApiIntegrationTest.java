package com.loanflow.loan;

import com.jayway.jsonpath.JsonPath;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.repository.LoanApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack API tests: Controller → Service → Repository → H2 (profile=test).
 * Does not touch Docker/prod MySQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoanApplicationApiIntegrationTest {

    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    private MockMvc mockMvc;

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
    @DisplayName("대출 신청 등록 후 단건 조회하면 SUBMITTED로 조회된다")
    void registerThenGetOne() throws Exception {
        long customerId = registerCustomer("대출고객1", "9101011234567");
        long applicationId = registerApplication(customerId, 5_000_000L, 24, "교육비");

        mockMvc.perform(get("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) applicationId))
                .andExpect(jsonPath("$.customerId").value((int) customerId))
                .andExpect(jsonPath("$.requestedAmount").value(5_000_000))
                .andExpect(jsonPath("$.loanTermMonths").value(24))
                .andExpect(jsonPath("$.purpose").value("교육비"))
                .andExpect(jsonPath("$.applicationStatus").value("SUBMITTED"));
    }

    @Test
    @DisplayName("동일 고객의 신청을 등록하면 고객별 목록에 모두 포함된다")
    void registerThenListByCustomer() throws Exception {
        long customerId = registerCustomer("대출고객2", "9101021234567");
        registerApplication(customerId, 3_000_000L, 12, "의료비");
        registerApplication(customerId, 7_000_000L, 36, "주택자금");

        mockMvc.perform(get("/api/customers/{customerId}/loan-applications", customerId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].customerId").value(org.hamcrest.Matchers.everyItem(
                        org.hamcrest.Matchers.is((int) customerId))));
    }

    @Test
    @DisplayName("SUBMITTED 신청을 취소하면 CANCELLED로 저장된다")
    void cancelPersistsCancelled() throws Exception {
        long customerId = registerCustomer("대출고객3", "9101031234567");
        long applicationId = registerApplication(customerId, 2_000_000L, 18, "차량");

        mockMvc.perform(delete("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("CANCELLED"));

        mockMvc.perform(get("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("CANCELLED"));
    }

    @Test
    @DisplayName("심사 시작 후 APPROVED 결과가 저장된다")
    void reviewThenApprovedPersisted() throws Exception {
        long applicationId = createUnderReviewApplication("9201011234567");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("APPROVED"));

        mockMvc.perform(get("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(jsonPath("$.applicationStatus").value("APPROVED"));
    }

    @Test
    @DisplayName("심사 시작 후 REJECTED 결과가 저장된다")
    void reviewThenRejectedPersisted() throws Exception {
        long applicationId = createUnderReviewApplication("9201021234567");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"REJECTED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("REJECTED"));

        mockMvc.perform(get("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(jsonPath("$.applicationStatus").value("REJECTED"));
    }

    @Test
    @DisplayName("심사 시작 후 SUPPLEMENT_REQUESTED 결과가 저장된다")
    void reviewThenSupplementPersisted() throws Exception {
        long applicationId = createUnderReviewApplication("9201031234567");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"SUPPLEMENT_REQUESTED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("SUPPLEMENT_REQUESTED"));

        mockMvc.perform(get("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(jsonPath("$.applicationStatus").value("SUPPLEMENT_REQUESTED"));
    }

    @Test
    @DisplayName("존재하지 않는 고객으로 신청하면 404를 반환한다")
    void registerWithMissingCustomer_returns404() throws Exception {
        mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applicationJson(999_999L, 1_000_000L, 12, "기타")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Customer with id 999999 not found"));
    }

    @Test
    @DisplayName("존재하지 않는 신청 조회는 404를 반환한다")
    void getMissingApplication_returns404() throws Exception {
        mockMvc.perform(get("/api/loan-applications/{id}", 999_999L)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("LoanApplication with id 999999 not found"));
    }

    @Test
    @DisplayName("UNDER_REVIEW가 아닌 신청에 결과 등록 시 409를 반환한다")
    void resultOnSubmitted_returns409() throws Exception {
        long customerId = registerCustomer("상태오류고객", "9301011234567");
        long applicationId = registerApplication(customerId, 1_000_000L, 12, "기타");

        mockMvc.perform(post("/api/loan-applications/{id}/result", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result":"APPROVED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Cannot approve from status: SUBMITTED"));
    }

    @Test
    @DisplayName("이미 APPROVED인 신청에 결과를 다시 등록하면 409를 반환한다")
    void resultOnAlreadyApproved_returns409() throws Exception {
        long applicationId = createUnderReviewApplication("9301021234567");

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
    }

    @Test
    @DisplayName("CANCELLED 신청은 심사를 시작할 수 없어 409를 반환한다")
    void startReviewOnCancelled_returns409() throws Exception {
        long customerId = registerCustomer("취소후심사", "9301031234567");
        long applicationId = registerApplication(customerId, 1_500_000L, 12, "기타");

        mockMvc.perform(delete("/api/loan-applications/{id}", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/loan-applications/{id}/review", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot start review from status: CANCELLED"));
    }

    private long createUnderReviewApplication(String rrn) throws Exception {
        long customerId = registerCustomer("심사고객-" + rrn.substring(0, 6), rrn);
        long applicationId = registerApplication(customerId, 4_000_000L, 24, "사업자금");

        mockMvc.perform(post("/api/loan-applications/{id}/review", applicationId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("UNDER_REVIEW"));

        return applicationId;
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

    private long registerApplication(
            long customerId,
            long amount,
            int termMonths,
            String purpose) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/loan-applications")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applicationJson(customerId, amount, termMonths, purpose)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationStatus").value("SUBMITTED"))
                .andReturn();

        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static String applicationJson(long customerId, long amount, int termMonths, String purpose) {
        return """
                {
                  "customerId": %d,
                  "requestedAmount": %d,
                  "loanTermMonths": %d,
                  "purpose": "%s"
                }
                """.formatted(customerId, amount, termMonths, purpose);
    }
}
