# Design Document

## Overview

LoanFlow는 Java 17과 Spring Boot 기반의 금융권 여신심사 및 대출 사후관리 백엔드 시스템이다.
고객 등록부터 대출 신청, 자동 심사, 담당자 승인, 대출 실행, 원리금균등상환 스케줄 생성, 상환 처리, 연체 관리까지의 전체 대출 생명주기를 REST API로 제공한다.

### 핵심 설계 원칙

- **계층 분리**: Controller → Service → Repository 계층을 엄격히 분리하고 비즈니스 로직은 Service 계층에 집중
- **DTO 경계**: Entity를 외부에 노출하지 않고 모든 API 입출력은 Request/Response DTO로 처리
- **금융 정확성**: 금액·이율 계산에 `BigDecimal`을 전용으로 사용하고 반올림 모드는 `HALF_UP` 적용
- **트랜잭션 원자성**: 상태 변경과 관련 레코드 생성을 단일 트랜잭션으로 묶어 데이터 정합성 보장
- **추적 가능성**: 모든 Entity에 `createdAt`/`updatedAt` 감사 필드 포함, 주요 이벤트는 별도 이력 테이블에 기록
- **보안**: Spring Security로 모든 `/api/**` 엔드포인트 인증 적용
- **컨테이너화**: 멀티 스테이지 Dockerfile로 빌드/런타임 환경 분리, non-root 사용자로 실행, 환경변수 기반 설정 주입
- **AWS 인프라 보안**: Public/Private Subnet 분리, 보안 그룹 최소 허용, Secrets Manager로 민감 정보 관리, IAM OIDC Keyless 배포

### 기술 스택

| 구분 | 기술 |
|------|------|
| 언어 | Java 17 |
| 프레임워크 | Spring Boot 4.1.2 |
| 영속성 | Spring Data JPA (Hibernate) |
| 데이터베이스 | MySQL 8 (운영), H2 인메모리 (테스트) |
| 보안 | Spring Security (HTTP Basic) |
| 빌드 | Gradle |
| 유틸리티 | Lombok |
| API 문서 | Swagger/OpenAPI 3.0 (springdoc-openapi) |
| 테스트 | JUnit 5, Mockito, Spring Boot Test |
| 컨테이너 | Docker (멀티 스테이지 빌드) |
| 컨테이너 레지스트리 | Amazon ECR |
| 컨테이너 오케스트레이션 | Amazon ECS Fargate |
| 데이터베이스 (운영) | Amazon RDS for MySQL 8.0 |
| 비밀 정보 관리 | AWS Secrets Manager |
| 로그 모니터링 | Amazon CloudWatch Logs |
| CI/CD | GitHub Actions (IAM OIDC) |

---

## Architecture

### 패키지 구조

```
com.loanflow
├── common
│   ├── config
│   │   ├── SecurityConfig.java
│   │   └── SwaggerConfig.java
│   ├── dto
│   │   └── ErrorResponse.java
│   ├── exception
│   │   ├── GlobalExceptionHandler.java
│   │   ├── ResourceNotFoundException.java
│   │   ├── DuplicateResourceException.java
│   │   └── InvalidStateException.java
│   └── entity
│       └── BaseEntity.java
├── customer
│   ├── controller
│   │   └── CustomerController.java
│   ├── service
│   │   └── CustomerService.java
│   ├── repository
│   │   └── CustomerRepository.java
│   ├── entity
│   │   └── Customer.java
│   └── dto
│       ├── CustomerRequest.java
│       ├── CustomerResponse.java
│       └── CustomerPageResponse.java
├── loan
│   ├── controller
│   │   └── LoanApplicationController.java
│   ├── service
│   │   └── LoanApplicationService.java
│   ├── repository
│   │   └── LoanApplicationRepository.java
│   ├── entity
│   │   └── LoanApplication.java
│   ├── dto
│   │   ├── LoanApplicationRequest.java
│   │   └── LoanApplicationResponse.java
│   └── enums
│       └── ApplicationStatus.java
├── underwriting
│   ├── controller
│   │   └── UnderwritingController.java
│   ├── service
│   │   ├── UnderwritingService.java
│   │   └── AutoUnderwritingEngine.java
│   ├── repository
│   │   └── UnderwritingResultRepository.java
│   ├── entity
│   │   └── UnderwritingResult.java
│   ├── dto
│   │   ├── DecisionRequest.java
│   │   ├── DecisionResponse.java
│   │   └── UnderwritingResultResponse.java
│   └── enums
│       ├── UnderwritingResultEnum.java
│       └── FinalDecision.java
├── decision
│   ├── controller
│   │   └── DecisionController.java
│   ├── service
│   │   └── DecisionService.java
│   ├── repository
│   │   └── DecisionRecordRepository.java
│   ├── entity
│   │   └── DecisionRecord.java
│   └── dto
│       ├── DecisionRequest.java
│       └── DecisionResponse.java
├── execution
│   ├── controller
│   │   └── LoanExecutionController.java
│   ├── service
│   │   └── LoanExecutionService.java
│   ├── repository
│   │   └── LoanExecutionRepository.java
│   ├── entity
│   │   └── LoanExecution.java
│   ├── dto
│   │   ├── LoanExecutionRequest.java
│   │   └── LoanExecutionResponse.java
│   └── enums
│       └── ExecutionStatus.java
├── repayment
│   ├── controller
│   │   └── RepaymentController.java
│   ├── service
│   │   ├── RepaymentScheduleService.java
│   │   ├── RepaymentService.java
│   │   └── PmtCalculator.java
│   ├── repository
│   │   ├── RepaymentScheduleRepository.java
│   │   └── RepaymentRecordRepository.java
│   ├── entity
│   │   ├── RepaymentSchedule.java
│   │   └── RepaymentRecord.java
│   ├── dto
│   │   ├── RepaymentRequest.java
│   │   ├── RepaymentResponse.java
│   │   └── RepaymentScheduleResponse.java
│   └── enums
│       └── ScheduleStatus.java
└── admin
    ├── controller
    │   └── AdminController.java
    ├── service
    │   └── OverdueService.java
    └── dto
        └── OverdueCheckResponse.java
```

### 계층 간 의존 관계

```mermaid
graph TD
    Client["REST Client"] --> C["Controller 계층"]
    C --> S["Service 계층"]
    S --> R["Repository 계층"]
    R --> DB["Database (MySQL / H2)"]
    S --> E["Entity"]
    C --> DTO["Request/Response DTO"]
    S --> DTO
```

---

## Components and Interfaces

### REST API 엔드포인트 명세

#### 고객 관리 (Customer)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/customers` | 고객 등록 | 201 |
| GET | `/api/customers/{customerId}` | 고객 단건 조회 | 200 |
| GET | `/api/customers` | 고객 목록 페이징 조회 | 200 |

**GET /api/customers 쿼리 파라미터**
- `page`: 페이지 번호 (0부터 시작, 기본값 0)
- `size`: 페이지 크기 (기본값 20, 최대 100)

#### 대출 신청 (LoanApplication)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/loan-applications` | 대출 신청 등록 | 201 |
| GET | `/api/loan-applications/{applicationId}` | 대출 신청 단건 조회 | 200 |
| GET | `/api/customers/{customerId}/loan-applications` | 고객별 신청 목록 조회 | 200 |
| DELETE | `/api/loan-applications/{applicationId}` | 대출 신청 취소 | 200 |

#### 자동 심사 (Underwriting)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/loan-applications/{applicationId}/underwriting` | 자동 심사 실행 / 재심사 | 200 |
| GET | `/api/loan-applications/{applicationId}/underwriting` | 심사 결과 조회 | 200 |

#### 담당자 결정 (Decision)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/loan-applications/{applicationId}/decision` | 담당자 최종 결정 | 200 |
| GET | `/api/loan-applications/{applicationId}/decisions` | 결정 이력 조회 | 200 |

#### 대출 실행 (LoanExecution)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/loan-applications/{applicationId}/execution` | 대출 실행 | 201 |
| GET | `/api/loan-applications/{applicationId}/execution` | 대출 실행 정보 조회 | 200 |

#### 상환 스케줄 및 상환 처리 (Repayment)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| GET | `/api/loan-executions/{executionId}/repayment-schedules` | 상환 스케줄 목록 조회 | 200 |
| POST | `/api/loan-executions/{executionId}/repayments` | 상환 처리 | 200 |
| GET | `/api/loan-executions/{executionId}/repayments` | 상환 내역 목록 조회 | 200 |

#### 관리자 (Admin)

| 메서드 | 경로 | 설명 | 성공 코드 |
|--------|------|------|-----------|
| POST | `/api/admin/overdue-check` | 연체 일괄 처리 | 200 |

---

### 핵심 컴포넌트 인터페이스

#### AutoUnderwritingEngine

```java
// com.loanflow.underwriting.service.AutoUnderwritingEngine
public class AutoUnderwritingEngine {

    // DSR 계산 및 판정
    public BigDecimal calculateDsr(BigDecimal annualRepayment, BigDecimal annualIncome);
    public UnderwritingResultEnum evaluateDsr(BigDecimal dsrRatio);
    
    // 신용점수 판정
    public UnderwritingResultEnum evaluateCreditScore(int creditScore);
    
    // 최종 권고 결정 (더 불리한 결과 반환)
    public UnderwritingResultEnum determineRecommendedResult(
        UnderwritingResultEnum dsrResult, 
        UnderwritingResultEnum creditScoreResult
    );
    
    // 연간 원리금 상환액 계산 (PMT × 12)
    public BigDecimal calculateAnnualRepayment(BigDecimal pmt, int loanTermMonths);
}
```

#### PmtCalculator

```java
// com.loanflow.repayment.service.PmtCalculator
public class PmtCalculator {

    // 월별 PMT 계산
    public BigDecimal calculate(BigDecimal principal, BigDecimal annualInterestRate, int termMonths);
    
    // 전체 상환 스케줄 항목 생성
    public List<ScheduleEntry> generateSchedule(
        BigDecimal principal, 
        BigDecimal annualInterestRate, 
        int termMonths, 
        LocalDate executionDate
    );
}
```

#### GlobalExceptionHandler

```java
// com.loanflow.common.exception.GlobalExceptionHandler
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(...);       // 404

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(...);      // 409

    @ExceptionHandler(InvalidStateException.class)
    public ResponseEntity<ErrorResponse> handleInvalidState(...);   // 409

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(...);     // 400

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneral(...);        // 500
}
```

---

## Data Models

### ERD (Entity Relationship Diagram)

```mermaid
erDiagram
    CUSTOMER {
        BIGINT id PK
        VARCHAR(100) name
        VARCHAR(13) resident_registration_number UK
        BIGINT annual_income
        VARCHAR(11) phone_number
        VARCHAR(255) email
        DATETIME created_at
        DATETIME updated_at
    }

    LOAN_APPLICATION {
        BIGINT id PK
        BIGINT customer_id FK
        BIGINT requested_amount
        INT loan_term_months
        VARCHAR(500) purpose
        VARCHAR(30) application_status
        DATETIME created_at
        DATETIME updated_at
    }

    UNDERWRITING_RESULT {
        BIGINT id PK
        BIGINT loan_application_id FK
        DECIMAL(5_2) dsr_ratio
        VARCHAR(20) dsr_result
        VARCHAR(20) credit_score_result
        VARCHAR(20) recommended_result
        DATETIME evaluated_at
        DATETIME created_at
        DATETIME updated_at
    }

    DECISION_RECORD {
        BIGINT id PK
        BIGINT loan_application_id FK
        VARCHAR(100) decided_by
        VARCHAR(30) final_decision
        VARCHAR(1000) comment
        DATETIME decided_at
        DATETIME created_at
        DATETIME updated_at
    }

    LOAN_EXECUTION {
        BIGINT id PK
        BIGINT loan_application_id FK UK
        BIGINT executed_amount
        DECIMAL(5_2) interest_rate
        VARCHAR(20) execution_status
        DATETIME executed_at
        DATETIME created_at
        DATETIME updated_at
    }

    REPAYMENT_SCHEDULE {
        BIGINT id PK
        BIGINT loan_execution_id FK
        INT installment_number
        DATE due_date
        DECIMAL(15_2) scheduled_amount
        DECIMAL(15_2) principal_portion
        DECIMAL(15_2) interest_portion
        DECIMAL(15_2) remaining_principal
        VARCHAR(20) schedule_status
        DATETIME created_at
        DATETIME updated_at
    }

    REPAYMENT_RECORD {
        BIGINT id PK
        BIGINT repayment_schedule_id FK
        DECIMAL(15_2) repaid_amount
        VARCHAR(50) repayment_method
        DATETIME repaid_at
        DATETIME created_at
        DATETIME updated_at
    }

    CUSTOMER ||--o{ LOAN_APPLICATION : "신청"
    LOAN_APPLICATION ||--o| UNDERWRITING_RESULT : "심사결과"
    LOAN_APPLICATION ||--o{ DECISION_RECORD : "결정이력"
    LOAN_APPLICATION ||--o| LOAN_EXECUTION : "실행"
    LOAN_EXECUTION ||--o{ REPAYMENT_SCHEDULE : "상환스케줄"
    REPAYMENT_SCHEDULE ||--o| REPAYMENT_RECORD : "상환내역"
```

### 상태 전이 다이어그램

#### ApplicationStatus 전이

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : POST /api/loan-applications
    SUBMITTED --> UNDER_REVIEW : POST .../underwriting (자동심사 실행)
    SUBMITTED --> CANCELLED : DELETE .../loan-applications/{id}
    UNDER_REVIEW --> APPROVED : POST .../decision (APPROVED)
    UNDER_REVIEW --> REJECTED : POST .../decision (REJECTED)
    UNDER_REVIEW --> SUPPLEMENT_REQUESTED : POST .../decision (REQUESTED_SUPPLEMENT)
    SUPPLEMENT_REQUESTED --> UNDER_REVIEW : POST .../underwriting (재심사)
    APPROVED --> [*] : POST .../execution (대출 실행)
    REJECTED --> [*]
    CANCELLED --> [*]
```

#### ScheduleStatus 전이

```mermaid
stateDiagram-v2
    [*] --> PENDING : RepaymentSchedule 생성 시
    PENDING --> PAID : POST .../repayments (상환 처리)
    PENDING --> OVERDUE : POST /api/admin/overdue-check (연체 처리)
    OVERDUE --> PAID : POST .../repayments (연체 상환 처리)
```

### 핵심 Entity 클래스 명세

#### BaseEntity

```java
// com.loanflow.common.entity.BaseEntity
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {
    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
```

#### Customer Entity

```java
@Entity @Table(name = "customer")
@Getter @NoArgsConstructor(access = PROTECTED)
public class Customer extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 13)
    private String residentRegistrationNumber;    // 저장 전 단방향 해시 처리

    @Column(nullable = false)
    private Long annualIncome;

    @Column(nullable = false, length = 11)
    private String phoneNumber;

    @Column(nullable = false)
    private String email;
}
```

> **보안 주의**: `residentRegistrationNumber`는 DB 저장 전 SHA-256 단방향 해시로 변환하여 저장하고, `CustomerResponse` DTO에서는 앞 6자리만 반환하고 나머지를 `*`로 마스킹한다 (예: `880101-*******`).

#### LoanApplication Entity

```java
@Entity @Table(name = "loan_application")
@Getter @NoArgsConstructor(access = PROTECTED)
public class LoanApplication extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(nullable = false)
    private Long requestedAmount;

    @Column(nullable = false)
    private Integer loanTermMonths;

    @Column(nullable = false, length = 500)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApplicationStatus applicationStatus;

    // 상태 전이 메서드 (도메인 로직)
    public void startReview() { ... }       // SUBMITTED or SUPPLEMENT_REQUESTED → UNDER_REVIEW
    public void approve() { ... }           // UNDER_REVIEW → APPROVED
    public void reject() { ... }            // UNDER_REVIEW → REJECTED
    public void requestSupplement() { ... } // UNDER_REVIEW → SUPPLEMENT_REQUESTED
    public void cancel() { ... }            // SUBMITTED → CANCELLED
}
```

#### UnderwritingResult Entity

```java
@Entity @Table(name = "underwriting_result")
@Getter @NoArgsConstructor(access = PROTECTED)
public class UnderwritingResult extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_application_id", nullable = false)
    private LoanApplication loanApplication;

    @Column(precision = 5, scale = 2)
    private BigDecimal dsrRatio;

    @Enumerated(EnumType.STRING)
    private UnderwritingResultEnum dsrResult;

    @Enumerated(EnumType.STRING)
    private UnderwritingResultEnum creditScoreResult;

    @Enumerated(EnumType.STRING)
    private UnderwritingResultEnum recommendedResult;

    private LocalDateTime evaluatedAt;
}
```

#### LoanExecution Entity

```java
@Entity @Table(name = "loan_execution")
@Getter @NoArgsConstructor(access = PROTECTED)
public class LoanExecution extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_application_id", nullable = false, unique = true)
    private LoanApplication loanApplication;

    @Column(nullable = false)
    private Long executedAmount;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRate;

    @Enumerated(EnumType.STRING)
    private ExecutionStatus executionStatus;

    private LocalDateTime executedAt;
}
```

#### RepaymentSchedule Entity

```java
@Entity @Table(name = "repayment_schedule")
@Getter @NoArgsConstructor(access = PROTECTED)
public class RepaymentSchedule extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_execution_id", nullable = false)
    private LoanExecution loanExecution;

    @Column(nullable = false)
    private Integer installmentNumber;

    @Column(nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal scheduledAmount;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal principalPortion;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal interestPortion;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal remainingPrincipal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScheduleStatus scheduleStatus;

    public void markPaid() { this.scheduleStatus = ScheduleStatus.PAID; }
    public void markOverdue() { this.scheduleStatus = ScheduleStatus.OVERDUE; }
}
```

### DTO 명세

#### CustomerRequest

```java
public record CustomerRequest(
    @NotBlank @Size(min = 1, max = 100) String name,
    @NotBlank @Pattern(regexp = "\\d{13}") String residentRegistrationNumber,
    @NotNull @Min(0) @Max(9_999_999_999L) Long annualIncome,
    @NotBlank @Pattern(regexp = "\\d{10,11}") String phoneNumber,
    @Email @NotBlank String email
) {}
```

#### CustomerResponse

```java
public record CustomerResponse(
    Long id,
    String name,
    String residentRegistrationNumber,  // 마스킹: "880101-*******"
    Long annualIncome,
    String phoneNumber,
    String email,
    LocalDateTime createdAt
) {}
```

#### LoanApplicationRequest

```java
public record LoanApplicationRequest(
    @NotNull Long customerId,
    @NotNull @Min(1) @Max(999_999_999) Long requestedAmount,
    @NotNull @Min(1) @Max(600) Integer loanTermMonths,
    @NotBlank @Size(max = 500) String purpose
) {}
```

#### DecisionRequest

```java
public record DecisionRequest(
    @NotBlank @Size(min = 1, max = 100) String decidedBy,
    @NotNull FinalDecision finalDecision,
    @Size(max = 1000) String comment
) {}
```

#### LoanExecutionRequest

```java
public record LoanExecutionRequest(
    @NotNull @Min(1) @Max(999_999_999_999L) Long executedAmount,
    @NotNull @DecimalMin("0.00") @DecimalMax("100.00") 
    @Digits(integer = 3, fraction = 2) BigDecimal interestRate
) {}
```

#### RepaymentRequest

```java
public record RepaymentRequest(
    @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal repaidAmount,
    @NotBlank String repaymentMethod,
    @NotNull Long scheduleId
) {}
```

#### ErrorResponse

```java
public record ErrorResponse(
    LocalDateTime timestamp,
    int status,
    String error,
    String message,
    String path
) {}
```

---

### 핵심 비즈니스 로직

#### DSR 계산 공식

```
DSR(%) = (연간 원리금 상환액 / 고객 연소득) × 100

연간 원리금 상환액 = PMT × min(loanTermMonths, 12)
  - 단, 상환 기간이 12개월 미만이면 실제 개월수 사용

예외 처리:
  - annualIncome ≤ 0 → DSR 판정 결과: FAIL

판정 기준:
  - DSR ≤ 40.00%  → PASS
  - 40.00% < DSR ≤ 50.00% → REVIEW
  - DSR > 50.00%  → FAIL
```

> **구현 주의**: DSR 계산은 `BigDecimal` 사용, 나눗셈 scale은 10 이상으로 설정하고 비교 시 `compareTo()` 사용. 판정 임계값은 `BigDecimal.valueOf(40)`, `BigDecimal.valueOf(50)`으로 선언.

#### 신용점수 판정 기준

```
판정 기준:
  - creditScore ≥ 700 → PASS
  - 650 ≤ creditScore ≤ 699 → REVIEW
  - creditScore < 650 → FAIL

입력 범위: 0 ~ 1000 (정수)
```

> **설계 결정**: `creditScore`는 `Customer` 엔티티가 아닌 `LoanApplication` 엔티티 또는 심사 요청 시 별도 필드로 수신한다. `LoanApplication` 에 `creditScore` 필드를 추가하거나, 심사 요청 시 요청 본문에 포함하는 방식을 선택한다. 여기서는 심사 실행 API 요청 본문 (`UnderwritingRequest`)에 `creditScore` 필드를 포함하는 방식을 채택한다.

#### 최종 심사 권고 결정

```
불리한 순서: FAIL > REVIEW > PASS

recommendedResult = max(dsrResult, creditScoreResult) under adversity ordering

예시:
  dsrResult=PASS, creditResult=REVIEW → recommendedResult=REVIEW
  dsrResult=FAIL, creditResult=PASS   → recommendedResult=FAIL
  dsrResult=REVIEW, creditResult=REVIEW → recommendedResult=REVIEW
```

#### PMT 계산 공식

```
월 이자율 r = annualInterestRate / 100 / 12  (BigDecimal, scale=10, HALF_UP)

경우 1: r = 0 (무이자)
  PMT = P / n

경우 2: r > 0
  PMT = P × r × (1 + r)^n / ((1 + r)^n - 1)
  
  계산 단계:
  1. monthlyRate = interestRate / 100 / 12  (scale=10, HALF_UP)
  2. onePlusR = 1 + monthlyRate
  3. onePlusRPowN = onePlusR.pow(n)                    (scale=10, HALF_UP)
  4. numerator = P × monthlyRate × onePlusRPowN        (scale=10, HALF_UP)
  5. denominator = onePlusRPowN - 1                    (scale=10, HALF_UP)
  6. PMT = numerator / denominator                     (scale=2, HALF_UP)

마지막 회차 조정:
  - 각 회차 이자부분: interestPortion_k = remainingPrincipal_(k-1) × monthlyRate (scale=2, HALF_UP)
  - 각 회차 원금부분: principalPortion_k = PMT - interestPortion_k
  - 마지막 회차: principalPortion_n = remainingPrincipal_(n-1) (잔여 원금 전액 상환)
  - 이를 통해 remainingPrincipal 마지막 값이 정확히 0원이 됨
```

#### 납기일 계산 (월말 처리)

```
dueDate_k = executionDate + k개월

단, 해당 월에 executionDate의 일자(day)가 존재하지 않는 경우 (예: 1월 31일 → 2월):
  dueDate_k = 해당 월의 말일

구현: YearMonth.of(year, month).atEndOfMonth() 활용
또는: executionDate.plusMonths(k).withDayOfMonth(
        Math.min(executionDate.getDayOfMonth(), 
                 YearMonth.of(...).lengthOfMonth())
      )
```

---

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: DSR 판정 임계값 일관성

*For any* 비음수 BigDecimal DSR 비율 값에 대해, `AutoUnderwritingEngine.evaluateDsr(dsrRatio)` 호출 결과는 반드시 다음 규칙을 만족한다: `dsrRatio ≤ 40.00`이면 `PASS`, `40.00 < dsrRatio ≤ 50.00`이면 `REVIEW`, `dsrRatio > 50.00`이면 `FAIL`.

**Validates: Requirements 3.2**

### Property 2: 신용점수 판정 임계값 일관성

*For any* 0 이상 1000 이하의 정수 신용점수 값에 대해, `AutoUnderwritingEngine.evaluateCreditScore(score)` 호출 결과는 반드시 다음 규칙을 만족한다: `score ≥ 700`이면 `PASS`, `650 ≤ score ≤ 699`이면 `REVIEW`, `score < 650`이면 `FAIL`.

**Validates: Requirements 3.3**

### Property 3: 최종 심사 권고 결정의 불리함 보존

*For any* 두 `UnderwritingResultEnum` 값 (`dsrResult`, `creditResult`)에 대해, `determineRecommendedResult(dsrResult, creditResult)` 결과는 반드시 두 값 중 더 불리한 쪽과 같아야 한다 (불리한 순서: `FAIL > REVIEW > PASS`). 즉 결과는 두 입력값보다 불리하지 않으며, 두 입력 중 하나와 반드시 일치한다.

**Validates: Requirements 3.4**

### Property 4: 상환 스케줄 원금 합계 보존

*For any* 유효한 (원금 P > 0, 이율 r ≥ 0, 기간 n ≥ 1) 조합으로 생성된 `RepaymentSchedule` 목록에 대해, 모든 회차의 `principalPortion` 합계는 정확히 원금 P와 같아야 한다 (마지막 회차 조정 포함).

**Validates: Requirements 6.2, 6.4**

### Property 5: 마지막 회차 잔여 원금 소진

*For any* 유효한 (원금 P > 0, 이율 r ≥ 0, 기간 n ≥ 1) 조합으로 생성된 `RepaymentSchedule` 목록에 대해, 마지막 회차 (installmentNumber = n)의 `remainingPrincipal`은 정확히 `BigDecimal.ZERO`와 같아야 한다.

**Validates: Requirements 6.4**

### Property 6: 무이자 대출 PMT의 균등성

*For any* 원금 P > 0, 기간 n ≥ 1, 이율 = 0인 경우, `PmtCalculator.calculate(P, 0, n)` 결과에서 모든 회차(마지막 조정 회차 제외)의 `scheduledAmount`는 동일해야 하며, `PMT = P / n` (반올림 오차 허용, 마지막 회차 조정)을 만족해야 한다.

**Validates: Requirements 6.2**

---

## Error Handling

### 전역 예외 처리기 (`GlobalExceptionHandler`)

모든 예외는 `@RestControllerAdvice`를 적용한 `GlobalExceptionHandler`에서 처리되어 일관된 JSON 오류 응답을 반환한다.

#### 오류 응답 형식

```json
{
  "timestamp": "2025-01-15T10:30:00",
  "status": 404,
  "error": "Not Found",
  "message": "Customer with id 999 not found",
  "path": "/api/customers/999"
}
```

#### 예외 처리 매핑

| 예외 클래스 | HTTP 상태 | 설명 |
|------------|-----------|------|
| `ResourceNotFoundException` | 404 | 리소스 미존재 (고객, 신청, 실행 등) |
| `DuplicateResourceException` | 409 | 중복 리소스 (주민등록번호 중복, 중복 실행 등) |
| `InvalidStateException` | 409 | 유효하지 않은 상태 전이 |
| `MethodArgumentNotValidException` | 400 | Bean Validation 실패 (필드별 오류 포함) |
| `HttpMessageNotReadableException` | 400 | 요청 본문 파싱 실패 |
| `Exception` | 500 | 처리되지 않은 일반 예외 |

#### Bean Validation 오류 응답 형식

```json
{
  "timestamp": "2025-01-15T10:30:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/customers",
  "fieldErrors": [
    { "field": "residentRegistrationNumber", "message": "must match \\d{13}" },
    { "field": "email", "message": "must be a well-formed email address" }
  ]
}
```

### 사용자 정의 예외 클래스

```java
// com.loanflow.common.exception
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String resourceName, Long id) {
        super(resourceName + " with id " + id + " not found");
    }
}

public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) { super(message); }
}

public class InvalidStateException extends RuntimeException {
    public InvalidStateException(String message) { super(message); }
}
```

### 상태 전이 위반 처리

Service 계층에서 허용되지 않은 상태 전이 시도 시 `InvalidStateException`을 발생시킨다.

```java
// 예시: LoanApplicationService
public void cancelApplication(Long applicationId) {
    LoanApplication app = findById(applicationId);
    if (app.getApplicationStatus() != ApplicationStatus.SUBMITTED) {
        throw new InvalidStateException(
            "Cannot cancel application in status: " + app.getApplicationStatus()
        );
    }
    app.cancel();
}
```

### 트랜잭션 롤백 처리

`@Transactional`이 적용된 Service 메서드에서 발생한 `RuntimeException`은 자동으로 트랜잭션을 롤백한다. 상환 처리 (`RepaymentService.processRepayment`) 중 `RepaymentRecord` 생성이나 `RepaymentSchedule` 상태 변경 중 어느 하나라도 실패하면 양쪽 모두 롤백되어 HTTP 500을 반환한다.

---

## Security Configuration

### Spring Security 설정 (`SecurityConfig`)

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll()
            )
            .httpBasic(Customizer.withDefaults())
            .sessionManagement(session -> 
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            );
        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder) {
        UserDetails admin = User.builder()
            .username("admin")
            .password(encoder.encode("loanflow2025"))
            .roles("ADMIN")
            .build();
        return new InMemoryUserDetailsManager(admin);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

### 인증 실패 응답

인증되지 않은 요청은 HTTP 401을 반환하며, 응답 본문은 `ErrorResponse` 형식을 따른다.

---

## 시퀀스 다이어그램

### 자동 심사 흐름

```mermaid
sequenceDiagram
    participant C as Client
    participant UC as UnderwritingController
    participant US as UnderwritingService
    participant AUE as AutoUnderwritingEngine
    participant LAR as LoanApplicationRepository
    participant URR as UnderwritingResultRepository

    C->>UC: POST /api/loan-applications/{id}/underwriting
    UC->>US: executeUnderwriting(applicationId, request)
    US->>LAR: findById(applicationId)
    LAR-->>US: LoanApplication
    US->>US: 상태 검증 (SUBMITTED or SUPPLEMENT_REQUESTED)
    US->>AUE: calculateDsr(annualRepayment, annualIncome)
    AUE-->>US: dsrRatio
    US->>AUE: evaluateDsr(dsrRatio)
    AUE-->>US: dsrResult
    US->>AUE: evaluateCreditScore(creditScore)
    AUE-->>US: creditScoreResult
    US->>AUE: determineRecommendedResult(dsrResult, creditScoreResult)
    AUE-->>US: recommendedResult
    US->>LAR: save (status → UNDER_REVIEW)
    US->>URR: save(UnderwritingResult)
    URR-->>US: saved result
    US-->>UC: UnderwritingResultResponse
    UC-->>C: 200 OK + body
```

### 대출 실행 + 상환 스케줄 생성 흐름

```mermaid
sequenceDiagram
    participant C as Client
    participant EC as LoanExecutionController
    participant ES as LoanExecutionService
    participant RSS as RepaymentScheduleService
    participant PC as PmtCalculator
    participant LER as LoanExecutionRepository
    participant RSR as RepaymentScheduleRepository

    C->>EC: POST /api/loan-applications/{id}/execution
    EC->>ES: executeL oan(applicationId, request)
    ES->>ES: 상태 검증 (APPROVED, 중복 실행 확인)
    ES->>LER: save(LoanExecution)
    LER-->>ES: savedExecution
    ES->>RSS: generateSchedule(savedExecution)
    RSS->>PC: generateSchedule(P, r, n, executionDate)
    PC-->>RSS: List<ScheduleEntry>
    RSS->>RSR: saveAll(repaymentSchedules)
    RSR-->>RSS: saved schedules
    RSS-->>ES: done
    ES-->>EC: LoanExecutionResponse
    EC-->>C: 201 Created + body
    Note over ES,RSR: 단일 @Transactional - 실패 시 전체 롤백
```

### 상환 처리 흐름

```mermaid
sequenceDiagram
    participant C as Client
    participant RC as RepaymentController
    participant RS as RepaymentService
    participant RSR as RepaymentScheduleRepository
    participant RRR as RepaymentRecordRepository

    C->>RC: POST /api/loan-executions/{id}/repayments
    RC->>RS: processRepayment(executionId, request)
    RS->>RSR: findByExecutionIdAndScheduleId(...)
    RSR-->>RS: RepaymentSchedule
    RS->>RS: 상태 검증 (PENDING or OVERDUE, not PAID)
    RS->>RS: 금액 검증 (repaidAmount == scheduledAmount)
    RS->>RRR: save(RepaymentRecord)
    RRR-->>RS: savedRecord
    RS->>RSR: save(schedule.markPaid())
    RSR-->>RS: updated
    RS-->>RC: RepaymentResponse
    RC-->>C: 200 OK + body
    Note over RS,RSR: 단일 @Transactional - 실패 시 전체 롤백
```

---

## Testing Strategy

### 개요

단위 테스트와 통합 테스트를 병행하여 비즈니스 로직의 정확성과 API 엔드포인트의 동작을 검증한다.

### 단위 테스트 대상

JUnit 5 + Mockito를 사용하고, Repository는 Mock 처리한다.

| 대상 클래스 | 주요 테스트 항목 |
|------------|-----------------|
| `AutoUnderwritingEngine` | DSR 판정 임계값 경계 테스트, 신용점수 판정 경계 테스트, 복합 결과 결정 로직 |
| `PmtCalculator` | r=0 케이스, r>0 케이스, 마지막 회차 원금 잔여 0 검증, 납기일 계산 |
| `GlobalExceptionHandler` | 각 예외 유형별 응답 형식 및 HTTP 상태 코드 |
| `LoanApplicationService` | 상태 전이 검증, 취소 거부 로직 |
| `UnderwritingService` | 상태 검증 로직, `AutoUnderwritingEngine` 연동 |
| `DecisionService` | REQUESTED_SUPPLEMENT 시 comment 필수 검증 |
| `RepaymentService` | 금액 불일치 거부, PAID 상태 중복 거부 |

**단위 테스트 예시 (AutoUnderwritingEngine)**

```java
@Test
void evaluateDsr_boundary_40percent() {
    // 40.00% 경계: PASS
    assertThat(engine.evaluateDsr(new BigDecimal("40.00"))).isEqualTo(PASS);
    // 40.01% 경계: REVIEW
    assertThat(engine.evaluateDsr(new BigDecimal("40.01"))).isEqualTo(REVIEW);
}

@Test
void evaluateDsr_zeroIncome() {
    // annualIncome = 0 → FAIL
    assertThat(engine.evaluateDsr(null)).isEqualTo(FAIL);
}
```

### 프로퍼티 기반 테스트 (Property-Based Testing)

**라이브러리**: [jqwik](https://jqwik.net/) (JUnit 5 기반 Java PBT 라이브러리)

**Gradle 의존성 추가**:
```groovy
testImplementation 'net.jqwik:jqwik:1.9.0'
```

각 프로퍼티 테스트는 최소 100회(기본값) 이상 반복 실행된다. 각 테스트에는 다음 형식의 태그를 주석으로 포함한다:

```
// Feature: loanflow-backend, Property N: <property_text>
```

#### Property 1: DSR 판정 임계값 일관성

```java
// Feature: loanflow-backend, Property 1: DSR 판정 임계값 일관성
@Property
void dsrEvaluation_matchesThresholds(@ForAll @BigRange(min = "0", max = "200") BigDecimal dsrRatio) {
    UnderwritingResultEnum result = engine.evaluateDsr(dsrRatio);
    int cmp40 = dsrRatio.compareTo(new BigDecimal("40.00"));
    int cmp50 = dsrRatio.compareTo(new BigDecimal("50.00"));
    if (cmp40 <= 0) assertThat(result).isEqualTo(PASS);
    else if (cmp50 <= 0) assertThat(result).isEqualTo(REVIEW);
    else assertThat(result).isEqualTo(FAIL);
}
```

#### Property 2: 신용점수 판정 임계값 일관성

```java
// Feature: loanflow-backend, Property 2: 신용점수 판정 임계값 일관성
@Property
void creditScoreEvaluation_matchesThresholds(@ForAll @IntRange(min = 0, max = 1000) int score) {
    UnderwritingResultEnum result = engine.evaluateCreditScore(score);
    if (score >= 700) assertThat(result).isEqualTo(PASS);
    else if (score >= 650) assertThat(result).isEqualTo(REVIEW);
    else assertThat(result).isEqualTo(FAIL);
}
```

#### Property 3: 최종 심사 권고 결정의 불리함 보존

```java
// Feature: loanflow-backend, Property 3: 최종 심사 권고 결정의 불리함 보존
@Property
void recommendedResult_isMoreAdverse(
    @ForAll UnderwritingResultEnum dsrResult,
    @ForAll UnderwritingResultEnum creditResult
) {
    UnderwritingResultEnum combined = engine.determineRecommendedResult(dsrResult, creditResult);
    int adversityOf(UnderwritingResultEnum r) { /* PASS=0, REVIEW=1, FAIL=2 */ }
    assertThat(adversityOf(combined))
        .isEqualTo(Math.max(adversityOf(dsrResult), adversityOf(creditResult)));
}
```

#### Property 4: 상환 스케줄 원금 합계 보존

```java
// Feature: loanflow-backend, Property 4: 상환 스케줄 원금 합계 보존
@Property
void schedule_principalPortionsSum_equalsOriginalPrincipal(
    @ForAll @LongRange(min = 1, max = 999_999_999) long principalLong,
    @ForAll @BigRange(min = "0.01", max = "30.00") BigDecimal annualRate,
    @ForAll @IntRange(min = 1, max = 600) int termMonths
) {
    BigDecimal principal = BigDecimal.valueOf(principalLong);
    List<ScheduleEntry> schedule = calculator.generateSchedule(principal, annualRate, termMonths, LocalDate.now());
    BigDecimal sumPrincipal = schedule.stream()
        .map(ScheduleEntry::principalPortion)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(sumPrincipal).isEqualByComparingTo(principal);
}
```

#### Property 5: 마지막 회차 잔여 원금 소진

```java
// Feature: loanflow-backend, Property 5: 마지막 회차 잔여 원금 소진
@Property
void schedule_lastInstallment_remainingPrincipalIsZero(
    @ForAll @LongRange(min = 1, max = 999_999_999) long principalLong,
    @ForAll @BigRange(min = "0.00", max = "30.00") BigDecimal annualRate,
    @ForAll @IntRange(min = 1, max = 600) int termMonths
) {
    List<ScheduleEntry> schedule = calculator.generateSchedule(
        BigDecimal.valueOf(principalLong), annualRate, termMonths, LocalDate.now()
    );
    BigDecimal lastRemaining = schedule.get(schedule.size() - 1).remainingPrincipal();
    assertThat(lastRemaining).isEqualByComparingTo(BigDecimal.ZERO);
}
```

#### Property 6: 무이자 대출 PMT의 균등성

```java
// Feature: loanflow-backend, Property 6: 무이자 대출 PMT의 균등성
@Property
void zeroInterest_schedule_pmtEqualsP_dividedBy_n(
    @ForAll @LongRange(min = 1, max = 999_999_999) long principalLong,
    @ForAll @IntRange(min = 1, max = 600) int termMonths
) {
    BigDecimal principal = BigDecimal.valueOf(principalLong);
    List<ScheduleEntry> schedule = calculator.generateSchedule(principal, BigDecimal.ZERO, termMonths, LocalDate.now());
    // 마지막 회차 제외한 모든 회차 scheduledAmount는 동일
    BigDecimal firstPmt = schedule.get(0).scheduledAmount();
    for (int i = 0; i < schedule.size() - 1; i++) {
        assertThat(schedule.get(i).scheduledAmount()).isEqualByComparingTo(firstPmt);
    }
    // 전체 합계는 원금과 같음 (마지막 회차 조정 포함)
    BigDecimal total = schedule.stream().map(ScheduleEntry::scheduledAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(total).isEqualByComparingTo(principal);
}
```

### 통합 테스트 대상

`@SpringBootTest` + H2 인메모리 DB + `MockMvc`를 사용한다.

```properties
# src/test/resources/application-test.properties
spring.datasource.url=jdbc:h2:mem:loanflow_test;MODE=MySQL
spring.datasource.driver-class-name=org.h2.Driver
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.database-platform=org.hibernate.dialect.H2Dialect
```

| 테스트 클래스 | 주요 검증 시나리오 |
|-------------|-------------------|
| `CustomerApiIntegrationTest` | 고객 등록 → 조회, 중복 RRN 등록 거부, 유효성 실패 |
| `LoanApplicationApiIntegrationTest` | 신청 등록 → 조회 → 취소, 고객 미존재 404, 상태 위반 409 |
| `UnderwritingApiIntegrationTest` | 자동심사 실행 → 결과 조회, 재심사 흐름, 상태 위반 거부 |
| `DecisionApiIntegrationTest` | 승인/반려/보완 각 경로, comment 미포함 거부, 이력 조회 |
| `LoanExecutionApiIntegrationTest` | 대출 실행 → 스케줄 자동 생성, 중복 실행 거부 |
| `RepaymentApiIntegrationTest` | 상환 처리, 금액 불일치 거부, OVERDUE 상환, PAID 중복 거부 |
| `OverdueCheckApiIntegrationTest` | 연체 처리 건수 반환, 트랜잭션 원자성 |
| `SecurityIntegrationTest` | 비인증 요청 401, Swagger 경로 허용 |

### 전체 대출 생명주기 E2E 통합 테스트

```
고객 등록 → 대출 신청 → 자동심사 → 담당자 승인 
→ 대출 실행 → 상환 스케줄 조회 → 상환 처리(2회차) 
→ 연체 처리 → 연체 상환
```

이 시나리오를 단일 통합 테스트 클래스 `LoanLifecycleIntegrationTest`에서 순차적으로 검증한다.

### 보안 고려사항

1. **주민등록번호 보호**: `Customer` 저장 시 SHA-256 단방향 해시 변환 처리. `CustomerResponse`에서는 앞 6자리만 노출하고 나머지 7자리를 `*`로 마스킹 (예: `880101-*******`).
2. **로그 마스킹**: `residentRegistrationNumber`, 계좌 관련 정보는 로그에 출력하지 않는다.
3. **SQL 인젝션 방지**: Spring Data JPA의 파라미터 바인딩으로 자동 방지.
4. **CSRF**: REST API (Stateless) 특성상 CSRF 비활성화 적용.
5. **비밀번호 저장**: 인메모리 사용자 비밀번호는 `BCryptPasswordEncoder`로 인코딩.
6. **민감 정보 응답 제외**: Entity를 직접 반환하지 않고 DTO를 통해 응답하여 내부 필드 노출 방지.

---

## Infrastructure & Deployment Design

### AWS 아키텍처 개요

LoanFlow 백엔드는 AWS 클라우드에 컨테이너 기반으로 배포된다. 핵심 원칙은 다음과 같다:

- **보안 경계 분리**: 인터넷에서 직접 접근 가능한 Public 계층(ALB)과 내부 전용 Private 계층(ECS 태스크, RDS)을 VPC Subnet으로 분리
- **민감 정보 격리**: DB 자격증명·비밀번호를 소스코드·이미지·환경변수 평문에 포함하지 않고 Secrets Manager로 관리
- **Keyless 배포**: GitHub Actions에서 AWS Access Key 없이 IAM OIDC로 임시 자격증명 발급
- **자동 복구**: ECS 서비스가 비정상 태스크를 자동 재시작, ALB 헬스체크 기반 트래픽 제어
- **7일 MVP 범위**: 단일 AZ, 최소 비용(t3.micro RDS, 0.25vCPU/0.5GB Fargate)으로 구성. 고가용성 Multi-AZ, Auto Scaling은 선택적 확장 항목으로 분류

### AWS 아키텍처 다이어그램

```mermaid
graph TD
    Internet["🌐 Internet"] -->|"HTTP :80"| ALB["Application Load Balancer\n(Public Subnet)"]
    ALB -->|"HTTP :8080"| ECS["ECS Fargate Task\n(Private Subnet)\nSpring Boot"]
    ECS -->|"MySQL :3306"| RDS["RDS for MySQL 8.0\n(Private Subnet)"]
    ECS -->|"HTTPS"| SM["AWS Secrets Manager"]
    ECS -->|"logs"| CW["CloudWatch Logs\n/ecs/loanflow"]
    
    GH["GitHub Actions"] -->|"OIDC 임시 자격증명"| IAM["IAM Role\n(github-actions-role)"]
    IAM -->|"push"| ECR["Amazon ECR\nloanflow-backend"]
    IAM -->|"deploy"| ECS
    ECR -->|"pull image"| ECS

    subgraph VPC["VPC (10.0.0.0/16)"]
        subgraph Public["Public Subnet (10.0.1.0/24)"]
            ALB
        end
        subgraph Private["Private Subnet (10.0.2.0/24)"]
            ECS
            RDS
        end
    end
```

### VPC 및 네트워크 설계

#### 네트워크 구성

| 구성 요소 | CIDR | 설명 |
|-----------|------|------|
| VPC | 10.0.0.0/16 | LoanFlow 전용 격리 네트워크 |
| Public Subnet | 10.0.1.0/24 | ALB 배치, Internet Gateway 연결 |
| Private Subnet | 10.0.2.0/24 | ECS 태스크, RDS 배치 |
| Internet Gateway | - | Public Subnet → 인터넷 출구 |
| NAT Gateway | Public Subnet | Private Subnet → 인터넷 아웃바운드 (ECR 이미지 Pull, Secrets Manager 접근) |

> **MVP 비용 최적화**: NAT Gateway 대신 VPC Endpoint(ECR, Secrets Manager)를 사용하면 NAT Gateway 비용을 절감할 수 있다. 7일 MVP에서는 NAT Gateway를 기본으로 사용하고, 비용이 문제가 될 경우 VPC Endpoint로 전환한다.

#### 보안 그룹 설계

**ALB 보안 그룹 (sg-alb)**

| 방향 | 프로토콜 | 포트 | 소스/대상 | 설명 |
|------|----------|------|-----------|------|
| Inbound | TCP | 80 | 0.0.0.0/0 | HTTP 수신 |
| Outbound | TCP | 8080 | sg-ecs | ECS 태스크 전달 |

**ECS 보안 그룹 (sg-ecs)**

| 방향 | 프로토콜 | 포트 | 소스/대상 | 설명 |
|------|----------|------|-----------|------|
| Inbound | TCP | 8080 | sg-alb | ALB에서만 수신 |
| Outbound | TCP | 3306 | sg-rds | RDS 접근 |
| Outbound | TCP | 443 | 0.0.0.0/0 | ECR, Secrets Manager HTTPS |

**RDS 보안 그룹 (sg-rds)**

| 방향 | 프로토콜 | 포트 | 소스/대상 | 설명 |
|------|----------|------|-----------|------|
| Inbound | TCP | 3306 | sg-ecs | ECS 태스크에서만 수신 |
| Outbound | 모두 차단 | - | - | 외부 아웃바운드 없음 |

### 컨테이너 설계 (Dockerfile)

#### 멀티 스테이지 Dockerfile

```dockerfile
# Stage 1: Build
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /workspace
COPY gradlew .
COPY gradle gradle
COPY build.gradle .
COPY settings.gradle .
COPY src src
RUN chmod +x ./gradlew && ./gradlew bootJar -x test --no-daemon

# Stage 2: Runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# 보안: non-root 사용자로 실행
RUN addgroup -S loanflow && adduser -S loanflow -G loanflow
USER loanflow

COPY --from=builder /workspace/build/libs/*.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
```

#### 환경 프로파일 분리

```
src/main/resources/
├── application.properties          # 공통 설정 (JPA, Logging 등)
├── application-local.properties    # 로컬 개발 (H2 또는 로컬 MySQL)
└── application-prod.properties     # 운영 환경 (환경변수 참조)
```

**application-prod.properties** (민감 정보는 환경변수로 주입):

```properties
spring.datasource.url=${DB_URL}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.database-platform=org.hibernate.dialect.MySQL8Dialect
logging.level.root=INFO
management.endpoints.web.exposure.include=health,info
management.endpoint.health.show-details=never
```

**application-local.properties** (로컬 개발용):

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/loanflow_dev
spring.datasource.username=root
spring.datasource.password=local-password
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
```

**application.properties** (공통):

```properties
spring.application.name=loanflow
server.port=8080
spring.jpa.open-in-view=false
```

### ECS Fargate 설계

#### Task Definition 명세

```json
{
  "family": "loanflow-backend",
  "networkMode": "awsvpc",
  "requiresCompatibilities": ["FARGATE"],
  "cpu": "256",
  "memory": "512",
  "executionRoleArn": "arn:aws:iam::ACCOUNT:role/loanflow-ecs-execution-role",
  "taskRoleArn": "arn:aws:iam::ACCOUNT:role/loanflow-ecs-task-role",
  "containerDefinitions": [
    {
      "name": "loanflow-backend",
      "image": "ACCOUNT.dkr.ecr.REGION.amazonaws.com/loanflow-backend:latest",
      "portMappings": [{"containerPort": 8080, "protocol": "tcp"}],
      "environment": [
        {"name": "SPRING_PROFILES_ACTIVE", "value": "prod"}
      ],
      "secrets": [
        {"name": "DB_URL",      "valueFrom": "arn:aws:secretsmanager:...:loanflow/db:url::"},
        {"name": "DB_USERNAME", "valueFrom": "arn:aws:secretsmanager:...:loanflow/db:username::"},
        {"name": "DB_PASSWORD", "valueFrom": "arn:aws:secretsmanager:...:loanflow/db:password::"}
      ],
      "logConfiguration": {
        "logDriver": "awslogs",
        "options": {
          "awslogs-group": "/ecs/loanflow",
          "awslogs-region": "ap-northeast-2",
          "awslogs-stream-prefix": "ecs"
        }
      },
      "healthCheck": {
        "command": ["CMD-SHELL", "wget -qO- http://localhost:8080/actuator/health || exit 1"],
        "interval": 30,
        "timeout": 10,
        "retries": 3,
        "startPeriod": 60
      }
    }
  ]
}
```

#### IAM 역할 분리

**loanflow-ecs-execution-role** (태스크 실행 역할 - ECS 인프라가 사용):

```json
{
  "Effect": "Allow",
  "Action": [
    "ecr:GetAuthorizationToken",
    "ecr:BatchCheckLayerAvailability",
    "ecr:GetDownloadUrlForLayer",
    "ecr:BatchGetImage",
    "logs:CreateLogStream",
    "logs:PutLogEvents",
    "secretsmanager:GetSecretValue"
  ],
  "Resource": "*"
}
```

**loanflow-ecs-task-role** (태스크 역할 - 애플리케이션 코드가 사용):
- MVP 범위에서는 추가 AWS 서비스 호출이 없으므로 빈 정책으로 생성 (최소 권한 원칙)

### AWS Secrets Manager 설계

#### 시크릿 구조

| 시크릿 이름 | 키 | 값 예시 | 설명 |
|------------|-----|---------|------|
| `loanflow/db` | `url` | `jdbc:mysql://loanflow.xxx.rds.amazonaws.com:3306/loanflow` | RDS 접속 URL |
| `loanflow/db` | `username` | `loanflow_app` | DB 사용자명 |
| `loanflow/db` | `password` | `<생성된 비밀번호>` | DB 비밀번호 |
| `loanflow/app` | `security_username` | `admin` | Spring Security 사용자 |
| `loanflow/app` | `security_password` | `<생성된 비밀번호>` | Spring Security 비밀번호 |

> ECS Task Definition의 `secrets` 필드를 통해 Secrets Manager 값이 컨테이너 환경변수로 주입된다. 애플리케이션 코드는 환경변수만 참조하므로 Secrets Manager SDK 의존성이 불필요하다.

### RDS for MySQL 설계

#### RDS 인스턴스 설정

| 항목 | 값 | 비고 |
|------|-----|------|
| 엔진 | MySQL 8.0 | |
| 인스턴스 클래스 | db.t3.micro | MVP 최소 비용 |
| 스토리지 | 20 GB gp2 | |
| Multi-AZ | 비활성화 | MVP; 운영 확장 시 활성화 |
| 퍼블릭 접근성 | 비활성화 | Private Subnet 전용 |
| 백업 보존 기간 | 7일 | |
| 보안 그룹 | sg-rds | ECS sg에서 3306만 허용 |
| Subnet Group | Private Subnet | 외부 직접 접근 불가 |

#### DB 초기화 전략

```
- spring.jpa.hibernate.ddl-auto=validate (운영)
- 초기 스키마는 Flyway 또는 application.properties의 spring.sql.init.schema-locations 사용
- MVP 범위: ddl-auto=update로 시작하고, 안정화 후 validate로 전환
```

### CI/CD 파이프라인 설계

#### 워크플로우 구조

```
.github/workflows/
├── pr-check.yml    # PR 시 CI (빌드 + 테스트)
└── deploy.yml      # main 브랜치 CD (빌드 + ECR Push + ECS 배포)
```

#### CI 워크플로우 (pr-check.yml)

```yaml
name: PR Check
on:
  pull_request:
    branches: [main]

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
      - name: Run Tests
        run: ./gradlew test --no-daemon
      - name: Upload Test Report
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: test-report
          path: build/reports/tests/
```

#### CD 워크플로우 (deploy.yml)

```yaml
name: Deploy to ECS
on:
  push:
    branches: [main]

env:
  AWS_REGION: ap-northeast-2
  ECR_REPOSITORY: loanflow-backend
  ECS_SERVICE: loanflow-service
  ECS_CLUSTER: loanflow-cluster
  CONTAINER_NAME: loanflow-backend

jobs:
  deploy:
    runs-on: ubuntu-latest
    permissions:
      id-token: write   # OIDC 토큰 발급 필수
      contents: read

    steps:
      - uses: actions/checkout@v4

      - name: Configure AWS credentials (OIDC)
        uses: aws-actions/configure-aws-credentials@v4
        with:
          role-to-assume: arn:aws:iam::ACCOUNT:role/github-actions-role
          aws-region: ${{ env.AWS_REGION }}

      - name: Login to Amazon ECR
        id: login-ecr
        uses: aws-actions/amazon-ecr-login@v2

      - name: Build and Push Docker image
        id: build-image
        env:
          ECR_REGISTRY: ${{ steps.login-ecr.outputs.registry }}
          IMAGE_TAG: ${{ github.sha }}
        run: |
          docker build -t $ECR_REGISTRY/$ECR_REPOSITORY:$IMAGE_TAG .
          docker push $ECR_REGISTRY/$ECR_REPOSITORY:$IMAGE_TAG
          echo "image=$ECR_REGISTRY/$ECR_REPOSITORY:$IMAGE_TAG" >> $GITHUB_OUTPUT

      - name: Download task definition
        run: |
          aws ecs describe-task-definition --task-definition loanflow-backend \
            --query taskDefinition > task-definition.json

      - name: Update ECS task definition with new image
        id: task-def
        uses: aws-actions/amazon-ecs-render-task-definition@v1
        with:
          task-definition: task-definition.json
          container-name: ${{ env.CONTAINER_NAME }}
          image: ${{ steps.build-image.outputs.image }}

      - name: Deploy to ECS
        uses: aws-actions/amazon-ecs-deploy-task-definition@v1
        with:
          task-definition: ${{ steps.task-def.outputs.task-definition }}
          service: ${{ env.ECS_SERVICE }}
          cluster: ${{ env.ECS_CLUSTER }}
          wait-for-service-stability: true
```

#### IAM OIDC 설정 (AWS 콘솔)

```
1. IAM → Identity Providers → "token.actions.githubusercontent.com" OIDC Provider 등록
   - Provider URL: https://token.actions.githubusercontent.com
   - Audience: sts.amazonaws.com

2. IAM Role "github-actions-role" 생성
   - 신뢰 정책:
     {
       "Effect": "Allow",
       "Principal": {
         "Federated": "arn:aws:iam::ACCOUNT:oidc-provider/token.actions.githubusercontent.com"
       },
       "Action": "sts:AssumeRoleWithWebIdentity",
       "Condition": {
         "StringEquals": {
           "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
           "token.actions.githubusercontent.com:sub": "repo:OWNER/loanflow:ref:refs/heads/main"
         }
       }
     }
   - 권한 정책:
     - ecr:GetAuthorizationToken, ecr:BatchCheckLayerAvailability, ecr:PutImage,
       ecr:InitiateLayerUpload, ecr:UploadLayerPart, ecr:CompleteLayerUpload,
       ecr:BatchGetImage, ecr:GetDownloadUrlForLayer
     - ecs:UpdateService, ecs:DescribeServices, ecs:DescribeTaskDefinition,
       ecs:RegisterTaskDefinition
     - iam:PassRole (loanflow-ecs-execution-role, loanflow-ecs-task-role에 한정)
```

> **보안 핵심**: GitHub Secrets에 AWS Access Key를 저장하지 않는다. `id-token: write` 권한과 `aws-actions/configure-aws-credentials@v4`의 `role-to-assume`으로 임시 자격증명만 발급한다.

### CloudWatch 로깅 설계

#### 로그 그룹 구성

| 로그 그룹 | 보존 기간 | 설명 |
|-----------|-----------|------|
| `/ecs/loanflow` | 30일 | ECS 컨테이너 stdout/stderr |

#### 로그 포맷

Spring Boot 기본 로그 포맷에 추적성을 위한 필드를 추가한다:

```properties
# application.properties
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level [%X{requestId}] %logger{36} - %msg%n
```

오류 로그 예시 (CloudWatch에서 조회 가능):
```
2025-11-18 10:30:00.123 [http-nio-8080-exec-1] ERROR [req-abc123] c.l.c.e.GlobalExceptionHandler - 
  status=404, path=/api/customers/999, message=Customer with id 999 not found
```

#### 헬스체크 엔드포인트

```properties
# application.properties
management.endpoints.web.exposure.include=health
management.endpoint.health.show-details=never
management.endpoints.web.base-path=/actuator
```

ALB와 ECS 헬스체크 모두 `GET /actuator/health` → HTTP 200 `{"status":"UP"}`을 기준으로 판단한다.

### 개발 환경 vs 운영 환경 비교

| 항목 | 로컬 (`local` 프로파일) | 운영 (`prod` 프로파일) |
|------|------------------------|----------------------|
| DB | 로컬 MySQL or H2 | RDS for MySQL (Private Subnet) |
| DB 자격증명 | application-local.properties | Secrets Manager → 환경변수 |
| Spring Security | InMemory (admin/admin123) | InMemory (Secrets Manager 주입) |
| 로그 | 콘솔 출력 | CloudWatch Logs |
| Swagger | 활성화 | 활성화 (ALB 뒤 접근) |
| 헬스체크 | 수동 확인 | ALB + ECS 자동 헬스체크 |

### 선택적 확장 항목 (MVP 이후)

아래 항목들은 7일 MVP 범위에 포함되지 않으며, 추후 필요 시 확장한다.

| 항목 | 설명 | 이유 |
|------|------|------|
| Multi-AZ RDS | 고가용성 DB 이중화 | 비용 2배, MVP에 불필요 |
| ECS Auto Scaling | CPU/메모리 기반 태스크 스케일 아웃 | 트래픽이 없는 MVP에 불필요 |
| HTTPS (ACM + ALB) | SSL/TLS 인증서 적용 | 도메인 필요, MVP는 HTTP로 테스트 |
| VPC Endpoint | NAT Gateway 없이 ECR, SM 접근 | 비용 절감 목적의 최적화 |
| RDS Proxy | 커넥션 풀 관리 | 소규모 MVP에 불필요 |
| CloudWatch Alarm | 오류율 임계치 알림 | MVP 이후 운영 단계 |
