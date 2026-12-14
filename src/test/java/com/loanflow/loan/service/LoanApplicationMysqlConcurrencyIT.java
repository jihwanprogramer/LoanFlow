package com.loanflow.loan.service;

import com.loanflow.common.crypto.RrnCryptoService;
import com.loanflow.common.exception.InvalidStateException;
import com.loanflow.customer.entity.Customer;
import com.loanflow.customer.repository.CustomerRepository;
import com.loanflow.loan.dto.LoanReviewResultRequest;
import com.loanflow.loan.entity.LoanApplication;
import com.loanflow.loan.enums.ApplicationStatus;
import com.loanflow.loan.enums.ReviewResult;
import com.loanflow.loan.repository.LoanApplicationRepository;
import com.loanflow.support.MysqlIntegrationTest;
import com.loanflow.support.MysqlItSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.PessimisticLockingFailureException;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MySQL 8.0.41 Testcontainers mirror of {@link LoanApplicationConcurrencyTest}.
 * Same assertions; records lock-timeout/deadlock separately without softening outcomes.
 */
@SpringBootTest
@MysqlIntegrationTest
class LoanApplicationMysqlConcurrencyIT extends MysqlItSupport {

    @Autowired
    private LoanApplicationService loanApplicationService;

    @Autowired
    private LoanApplicationRepository loanApplicationRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RrnCryptoService rrnCryptoService;

    @BeforeEach
    void cleanDatabase() {
        loanApplicationRepository.deleteAll();
        customerRepository.deleteAll();
    }

    @Test
    @DisplayName("MySQL: 동일 신청에 APPROVED/REJECTED 동시 요청 시 하나만 성공하고 최종 상태는 단일 결과다")
    void concurrentReviewResults_onlyOneSucceeds() throws Exception {
        Long applicationId = createUnderReviewApplication("8401011234567");

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger lockFailures = new AtomicInteger();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> approved = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.submitReviewResult(
                        applicationId, new LoanReviewResultRequest(ReviewResult.APPROVED));
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            Future<?> rejected = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.submitReviewResult(
                        applicationId, new LoanReviewResultRequest(ReviewResult.REJECTED));
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            approved.get(15, TimeUnit.SECONDS);
            rejected.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("MYSQL_CONC_REVIEW successes=" + successes.get()
                + " conflicts=" + conflicts.get()
                + " lockFailures=" + lockFailures.get());

        assertThat(unexpected.get()).isNull();
        assertThat(lockFailures.get()).as("lock timeout/deadlock must not replace InvalidState conflict").isZero();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);

        ApplicationStatus finalStatus = loanApplicationRepository.findById(applicationId)
                .orElseThrow()
                .getApplicationStatus();
        assertThat(finalStatus).isIn(ApplicationStatus.APPROVED, ApplicationStatus.REJECTED);
        System.out.println("MYSQL_CONC_REVIEW finalStatus=" + finalStatus);
    }

    @Test
    @DisplayName("MySQL: 동일 SUBMITTED 신청에 cancel과 startReview가 동시에 오면 하나만 성공한다")
    void concurrentCancelAndStartReview_onlyOneSucceeds() throws Exception {
        Long applicationId = createSubmittedApplication("8401021234567");

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger lockFailures = new AtomicInteger();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> cancel = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.cancelApplication(applicationId);
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            Future<?> review = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.startReview(applicationId);
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            cancel.get(15, TimeUnit.SECONDS);
            review.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("MYSQL_CONC_CANCEL_REVIEW successes=" + successes.get()
                + " conflicts=" + conflicts.get()
                + " lockFailures=" + lockFailures.get());

        assertThat(unexpected.get()).isNull();
        assertThat(lockFailures.get()).isZero();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);

        ApplicationStatus finalStatus = loanApplicationRepository.findById(applicationId)
                .orElseThrow()
                .getApplicationStatus();
        assertThat(finalStatus).isIn(ApplicationStatus.CANCELLED, ApplicationStatus.UNDER_REVIEW);
        System.out.println("MYSQL_CONC_CANCEL_REVIEW finalStatus=" + finalStatus);
    }

    @Test
    @DisplayName("MySQL: 동일 신청에 cancel을 동시에 두 번 요청하면 하나만 성공하고 최종 상태는 CANCELLED다")
    void concurrentDuplicateCancel_onlyOneSucceeds() throws Exception {
        Long applicationId = createSubmittedApplication("8401041234567");

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger lockFailures = new AtomicInteger();
        AtomicReference<Throwable> unexpected = new AtomicReference<>();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.cancelApplication(applicationId);
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            Future<?> second = pool.submit(() -> runWhenReady(ready, start, () -> {
                loanApplicationService.cancelApplication(applicationId);
                successes.incrementAndGet();
            }, conflicts, lockFailures, unexpected));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("MYSQL_CONC_DUP_CANCEL successes=" + successes.get()
                + " conflicts=" + conflicts.get()
                + " lockFailures=" + lockFailures.get());

        assertThat(unexpected.get()).isNull();
        assertThat(lockFailures.get()).isZero();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
        assertThat(loanApplicationRepository.findById(applicationId).orElseThrow().getApplicationStatus())
                .isEqualTo(ApplicationStatus.CANCELLED);
        System.out.println("MYSQL_CONC_DUP_CANCEL finalStatus=CANCELLED");
    }

    @Test
    @DisplayName("MySQL: 동일 고객의 진행 중 신청이 여러 건이어도 등록은 허용된다(스펙상 다건 신청 가능)")
    void multipleApplicationsPerCustomer_allowed() {
        Customer customer = persistCustomer("MySQL다건고객", "8401031234567");

        LoanApplication first = loanApplicationRepository.saveAndFlush(
                new LoanApplication(customer, 1_000_000L, 12, "첫번째"));
        LoanApplication second = loanApplicationRepository.saveAndFlush(
                new LoanApplication(customer, 2_000_000L, 24, "두번째"));

        List<LoanApplication> apps = loanApplicationRepository.findByCustomerId(customer.getId());
        assertThat(apps).extracting(LoanApplication::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
        System.out.println("MYSQL_MULTI_APP count=" + apps.size());
    }

    private void runWhenReady(
            CountDownLatch ready,
            CountDownLatch start,
            Runnable action,
            AtomicInteger conflicts,
            AtomicInteger lockFailures,
            AtomicReference<Throwable> unexpected) {
        try {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("start latch timeout");
            }
            action.run();
        } catch (InvalidStateException ex) {
            conflicts.incrementAndGet();
        } catch (PessimisticLockingFailureException ex) {
            lockFailures.incrementAndGet();
            System.out.println("MYSQL_LOCK_FAILURE=" + ex.getClass().getName() + ": " + ex.getMessage());
        } catch (RuntimeException ex) {
            unexpected.compareAndSet(null, ex);
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private Long createSubmittedApplication(String rrn) {
        Customer customer = persistCustomer("MySQL동시-" + rrn.substring(4, 10), rrn);
        return loanApplicationRepository.saveAndFlush(
                new LoanApplication(customer, 3_000_000L, 24, "MySQL동시성")).getId();
    }

    private Long createUnderReviewApplication(String rrn) {
        Long id = createSubmittedApplication(rrn);
        loanApplicationService.startReview(id);
        return id;
    }

    private Customer persistCustomer(String name, String rrn) {
        String hmac = rrnCryptoService.hmac(rrn);
        String encrypted = rrnCryptoService.encrypt(rrn);
        return customerRepository.saveAndFlush(new Customer(
                name,
                encrypted,
                hmac,
                50_000_000L,
                "01055556666",
                rrn + "@example.com"
        ));
    }
}
