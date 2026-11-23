package com.loanflow.customer;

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
class CustomerApiIntegrationTest {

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
    @DisplayName("고객 등록 후 단건 조회하면 저장된 마스킹 주민번호와 필드가 반환된다")
    void registerThenGetOne() throws Exception {
        long customerId = registerCustomer("김통합", "9001011234567", "kim@example.com");

        mockMvc.perform(get("/api/customers/{id}", customerId)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) customerId))
                .andExpect(jsonPath("$.name").value("김통합"))
                .andExpect(jsonPath("$.residentRegistrationNumber").value("900101-*******"))
                .andExpect(jsonPath("$.annualIncome").value(40_000_000))
                .andExpect(jsonPath("$.phoneNumber").value("01011112222"))
                .andExpect(jsonPath("$.email").value("kim@example.com"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("고객을 여러 명 등록하면 목록 조회에 모두 포함된다")
    void registerThenList() throws Exception {
        registerCustomer("고객A", "9001011111111", "a@example.com");
        registerCustomer("고객B", "9001022222222", "b@example.com");

        mockMvc.perform(get("/api/customers")
                        .param("page", "0")
                        .param("size", "20")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[*].name").value(org.hamcrest.Matchers.containsInAnyOrder("고객A", "고객B")));
    }

    @Test
    @DisplayName("존재하지 않는 고객 ID 조회는 404를 반환한다")
    void getMissingCustomer_returns404() throws Exception {
        mockMvc.perform(get("/api/customers/{id}", 999_999L)
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Customer with id 999999 not found"));
    }

    @Test
    @DisplayName("동일 주민번호로 재등록하면 409를 반환한다")
    void registerDuplicateRrn_returns409() throws Exception {
        registerCustomer("첫번째", "8801011234567", "first@example.com");

        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson("두번째", "8801011234567", "second@example.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private long registerCustomer(String name, String rrn, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson(name, rrn, email)))
                .andExpect(status().isCreated())
                .andReturn();

        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static String customerJson(String name, String rrn, String email) {
        return """
                {
                  "name": "%s",
                  "residentRegistrationNumber": "%s",
                  "annualIncome": 40000000,
                  "phoneNumber": "01011112222",
                  "email": "%s"
                }
                """.formatted(name, rrn, email);
    }
}
