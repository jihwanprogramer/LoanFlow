package com.loanflow.customer.service;

import com.loanflow.common.exception.DuplicateResourceException;
import com.loanflow.customer.dto.CustomerRequest;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.repository.LoanApplicationRepository;
import com.loanflow.support.MysqlIntegrationTest;
import com.loanflow.support.MysqlItSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MySQL 8.0.41 Testcontainers mirror of {@link CustomerConcurrencyTest}.
 * UNIQUE(resident_registration_number_hmac) + service mapping to DuplicateResourceException.
 */
@SpringBootTest
@MysqlIntegrationTest
class CustomerMysqlConcurrencyIT extends MysqlItSupport {

    private static final String DUPLICATE_RRN = "8501011234567";

    @Autowired
    private CustomerService customerService;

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
    @DisplayName("MySQL: 동일 주민번호 순차 재등록은 DuplicateResourceException을 발생시킨다")
    void sequentialDuplicateRegister_throwsDuplicate() {
        customerService.registerCustomer(request("첫번째", DUPLICATE_RRN, "mysql-first@example.com"));

        assertThatThrownBy(() ->
                customerService.registerCustomer(request("두번째", DUPLICATE_RRN, "mysql-second@example.com")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already exists");

        assertThat(customerRepository.count()).isEqualTo(1);
        System.out.println("MYSQL_CUST_SEQ_DUP count=1");
    }

    @Test
    @DisplayName("MySQL: 동일 주민번호 동시 등록 시 하나만 성공하고 나머지는 중복으로 거부된다")
    void concurrentDuplicateRegister_onlyOnePersists() throws Exception {
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> runRegister(
                    ready, start, "동시A", "mysql-a@example.com", successes, duplicates, unexpected));
            Future<?> second = pool.submit(() -> runRegister(
                    ready, start, "동시B", "mysql-b@example.com", successes, duplicates, unexpected));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("MYSQL_CUST_CONC_DUP successes=" + successes.get()
                + " duplicates=" + duplicates.get()
                + " rows=" + customerRepository.count());

        assertThat(unexpected.get()).isNull();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(duplicates.get()).isEqualTo(1);
        assertThat(customerRepository.count()).isEqualTo(1);
    }

    private void runRegister(
            CountDownLatch ready,
            CountDownLatch start,
            String name,
            String email,
            AtomicInteger successes,
            AtomicInteger duplicates,
            AtomicReference<Throwable> unexpected) {
        try {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("start latch timeout");
            }
            customerService.registerCustomer(request(name, DUPLICATE_RRN, email));
            successes.incrementAndGet();
        } catch (DuplicateResourceException ex) {
            duplicates.incrementAndGet();
        } catch (RuntimeException ex) {
            unexpected.compareAndSet(null, ex);
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private static CustomerRequest request(String name, String rrn, String email) {
        return new CustomerRequest(name, rrn, 40_000_000L, "01077778888", email);
    }
}
