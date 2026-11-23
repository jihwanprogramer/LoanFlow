package com.loanflow.customer.controller;

import com.loanflow.common.exception.DuplicateResourceException;
import com.loanflow.common.exception.ResourceNotFoundException;
import com.loanflow.customer.dto.CustomerPageResponse;
import com.loanflow.customer.dto.CustomerResponse;
import com.loanflow.customer.service.CustomerService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerControllerTest {

    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @Test
    @DisplayName("고객 등록 성공 시 201과 CustomerResponse JSON을 반환한다")
    void registerCustomer_success_returns201() throws Exception {
        CustomerResponse response = sampleCustomer(1L);
        given(customerService.registerCustomer(any())).willReturn(response);

        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "홍길동",
                                  "residentRegistrationNumber": "9001011234567",
                                  "annualIncome": 50000000,
                                  "phoneNumber": "01012345678",
                                  "email": "hong@example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("홍길동"))
                .andExpect(jsonPath("$.residentRegistrationNumber").value("900101-*******"))
                .andExpect(jsonPath("$.annualIncome").value(50000000))
                .andExpect(jsonPath("$.phoneNumber").value("01012345678"))
                .andExpect(jsonPath("$.email").value("hong@example.com"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("고객 등록 요청 검증 실패 시 400과 fieldErrors를 반환한다")
    void registerCustomer_validationFailure_returns400() throws Exception {
        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "residentRegistrationNumber": "bad",
                                  "annualIncome": -1,
                                  "phoneNumber": "123",
                                  "email": "not-an-email"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/customers"))
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    @DisplayName("고객 등록 시 주민번호 중복이면 409를 반환한다")
    void registerCustomer_duplicate_returns409() throws Exception {
        given(customerService.registerCustomer(any()))
                .willThrow(new DuplicateResourceException(
                        "Customer with the same resident registration number already exists"));

        mockMvc.perform(post("/api/customers")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "홍길동",
                                  "residentRegistrationNumber": "9001011234567",
                                  "annualIncome": 50000000,
                                  "phoneNumber": "01012345678",
                                  "email": "hong@example.com"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(
                        "Customer with the same resident registration number already exists"))
                .andExpect(jsonPath("$.path").value("/api/customers"));
    }

    @Test
    @DisplayName("고객 단건 조회 성공 시 200과 CustomerResponse JSON을 반환한다")
    void getCustomer_success_returns200() throws Exception {
        given(customerService.getCustomer(1L)).willReturn(sampleCustomer(1L));

        mockMvc.perform(get("/api/customers/1").with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("홍길동"))
                .andExpect(jsonPath("$.residentRegistrationNumber").value("900101-*******"));
    }

    @Test
    @DisplayName("존재하지 않는 고객 조회 시 404를 반환한다")
    void getCustomer_missing_returns404() throws Exception {
        given(customerService.getCustomer(999L))
                .willThrow(new ResourceNotFoundException("Customer", 999L));

        mockMvc.perform(get("/api/customers/999").with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Customer with id 999 not found"))
                .andExpect(jsonPath("$.path").value("/api/customers/999"));
    }

    @Test
    @DisplayName("고객 목록 조회 성공 시 200과 페이지 JSON을 반환한다")
    void getCustomers_success_returns200() throws Exception {
        CustomerPageResponse page = new CustomerPageResponse(
                List.of(sampleCustomer(1L)), 1L, 0, 20);
        given(customerService.getCustomers(any(Pageable.class))).willReturn(page);

        mockMvc.perform(get("/api/customers")
                        .param("page", "0")
                        .param("size", "20")
                        .with(httpBasic(ADMIN_USER, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].name").value("홍길동"));
    }

    private static CustomerResponse sampleCustomer(Long id) {
        return new CustomerResponse(
                id,
                "홍길동",
                "900101-*******",
                50_000_000L,
                "01012345678",
                "hong@example.com",
                LocalDateTime.of(2026, 3, 1, 10, 0)
        );
    }
}
