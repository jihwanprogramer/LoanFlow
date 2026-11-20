package com.loanflow.customer.repository;

import com.loanflow.customer.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByResidentRegistrationNumberHmac(String hmac);

    Optional<Customer> findByResidentRegistrationNumberHmac(String hmac);
}
