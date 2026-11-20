package com.loanflow.customer.service;

import com.loanflow.common.crypto.RrnCryptoService;
import com.loanflow.common.exception.DuplicateResourceException;
import com.loanflow.common.exception.ResourceNotFoundException;
import com.loanflow.customer.dto.CustomerPageResponse;
import com.loanflow.customer.dto.CustomerRequest;
import com.loanflow.customer.dto.CustomerResponse;
import com.loanflow.customer.entity.Customer;
import com.loanflow.customer.repository.CustomerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerRepository customerRepository;
    private final RrnCryptoService rrnCryptoService;

    public CustomerService(CustomerRepository customerRepository, RrnCryptoService rrnCryptoService) {
        this.customerRepository = customerRepository;
        this.rrnCryptoService = rrnCryptoService;
    }

    @Transactional
    public CustomerResponse registerCustomer(CustomerRequest request) {
        String hmac = rrnCryptoService.hmac(request.residentRegistrationNumber());

        if (customerRepository.existsByResidentRegistrationNumberHmac(hmac)) {
            throw new DuplicateResourceException(
                    "Customer with the same resident registration number already exists");
        }

        String encrypted = rrnCryptoService.encrypt(request.residentRegistrationNumber());
        Customer customer = new Customer(
                request.name(),
                encrypted,
                hmac,
                request.annualIncome(),
                request.phoneNumber(),
                request.email()
        );

        try {
            // flush so UNIQUE violations surface here, before the method returns successfully
            Customer saved = customerRepository.saveAndFlush(customer);
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Transaction is rollback-only after the constraint failure; rethrow as domain 409.
            // Do not continue work or return normally in this transaction.
            throw new DuplicateResourceException(
                    "Customer with the same resident registration number already exists");
        }
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", customerId));
        return toResponse(customer);
    }

    @Transactional(readOnly = true)
    public CustomerPageResponse getCustomers(Pageable pageable) {
        Pageable safePageable = sanitizePageable(pageable);
        Page<Customer> page = customerRepository.findAll(safePageable);

        List<CustomerResponse> content = page.getContent().stream()
                .map(this::toResponse)
                .toList();

        return new CustomerPageResponse(
                content,
                page.getTotalElements(),
                page.getNumber(),
                page.getSize()
        );
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int size = Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);
        if (size < 1) {
            size = 20;
        }
        return PageRequest.of(pageable.getPageNumber(), size, pageable.getSort());
    }

    private CustomerResponse toResponse(Customer customer) {
        String plainRrn = rrnCryptoService.decrypt(customer.getResidentRegistrationNumberEncrypted());
        String maskedRrn = maskRrn(plainRrn);
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                maskedRrn,
                customer.getAnnualIncome(),
                customer.getPhoneNumber(),
                customer.getEmail(),
                customer.getCreatedAt()
        );
    }

    private String maskRrn(String plainRrn) {
        String front = plainRrn.substring(0, 6);
        return front + "-*******";
    }
}
