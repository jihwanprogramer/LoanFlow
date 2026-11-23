package com.loanflow.loan.repository;

import com.loanflow.loan.entity.LoanApplication;
import com.loanflow.loan.enums.ApplicationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LoanApplicationRepository extends JpaRepository<LoanApplication, Long> {

    List<LoanApplication> findByCustomerId(Long customerId);

    List<LoanApplication> findByCustomerIdAndApplicationStatus(
            Long customerId,
            ApplicationStatus applicationStatus);

    /**
     * Loads a row with PESSIMISTIC_WRITE so concurrent cancel / review / result
     * transitions on the same application are serialized (no lost updates).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select la from LoanApplication la where la.id = :id")
    Optional<LoanApplication> findByIdForUpdate(@Param("id") Long id);
}
