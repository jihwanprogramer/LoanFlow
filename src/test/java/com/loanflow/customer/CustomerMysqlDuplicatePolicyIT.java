package com.loanflow.customer;

import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.repository.LoanApplicationRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MySQL 8.0.41: duplicate resident-ID registration maps to HTTP 409; no duplicate rows.
 */
@SpringBootTest
@AutoConfigureMockMvc
@MysqlIntegrationTest
class CustomerMysqlDuplicatePolicyIT extends MysqlItSupport {

    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";
    private static final String RRN = "8701011234567";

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
    @DisplayName("MySQL HTTP: 동일 주민번호 재등록은 409이고 row는 1건")
    void registerDuplicateRrn_returns409() throws Exception {
        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson("첫번째", RRN, "mysql-dup-a@example.com")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerJson("두번째", RRN, "mysql-dup-b@example.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(
                        "Customer with the same resident registration number already exists"));

        assertThat(customerRepository.count()).isEqualTo(1);
        System.out.println("MYSQL_HTTP_CUST_DUP=409 rows=1");
    }

    private static String customerJson(String name, String rrn, String email) {
        return """
                {
                  "name": "%s",
                  "residentRegistrationNumber": "%s",
                  "annualIncome": 40000000,
                  "phoneNumber": "01077778888",
                  "email": "%s"
                }
                """.formatted(name, rrn, email);
    }
}
