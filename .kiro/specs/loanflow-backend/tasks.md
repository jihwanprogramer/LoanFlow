# Implementation Plan: LoanFlow Backend

## Overview

Java 17 + Spring Boot 기반 금융권 여신심사 및 대출 사후관리 백엔드 시스템을 7일 MVP 일정으로 구현한다.
금융 업무 기능(Req 1~11)을 우선 구현하고, AWS 인프라(Req 12~17)를 병행하여 완성한다.
Controller → Service → Repository 계층을 엄격히 분리하고, 금액 계산에는 `BigDecimal`을 전용으로 사용한다.

---

## Tasks

### Day 1 — 프로젝트 설정 및 도메인 기반 구조

- [ ] 1. 프로젝트 기반 설정 및 공통 인프라 구현
  - [x] 1.1 `build.gradle`에 의존성 추가 및 패키지 구조 생성
    - springdoc-openapi(`springdoc-openapi-starter-webmvc-ui`), jqwik(`net.jqwik:jqwik:1.9.0`) 의존성 추가
    - `com.loanflow` 하위에 `common`, `customer`, `loan`, `underwriting`, `decision`, `execution`, `repayment`, `admin` 패키지 디렉터리 생성
    - `src/main/resources/`에 `application.properties`, `application-local.properties`, `application-prod.properties` 생성
    - `src/test/resources/application-test.properties` 생성 (H2 인메모리 DB, `MODE=MySQL`)
    - _Requirements: 11.1, 12.4_

  - [ ] 1.2 `BaseEntity` 및 감사 설정 구현
    - `com.loanflow.common.entity.BaseEntity` — `@MappedSuperclass`, `@EntityListeners(AuditingEntityListener.class)`, `createdAt`/`updatedAt` 필드
    - `DemoApplication`에 `@EnableJpaAuditing` 추가
    - _Requirements: 11.4_

  - [x] 1.3 공통 예외 클래스 및 `GlobalExceptionHandler` 구현
    - `ResourceNotFoundException`, `DuplicateResourceException`, `InvalidStateException` 클래스 작성
    - `ErrorResponse` record (timestamp, status, error, message, path, fieldErrors) 작성
    - `GlobalExceptionHandler` — `@RestControllerAdvice`, 각 예외 유형별 핸들러 메서드 (404/409/400/500) 작성
    - `MethodArgumentNotValidException` 처리 시 필드별 오류 목록 포함
    - _Requirements: 10.1, 10.2, 10.3_

  - [ ] 1.4 `SecurityConfig` 및 `SwaggerConfig` 구현
    - `SecurityConfig` — `/api/**` 인증 필수, `/swagger-ui/**`·`/v3/api-docs/**` 허용, HTTP Basic, Stateless 세션, BCrypt 인코더
    - `SecurityConfig` — `InMemoryUserDetailsManager`로 `admin` 계정 등록 (비밀번호는 환경변수 `SECURITY_PASSWORD`에서 주입, 없으면 로컬 기본값 사용)
    - `SwaggerConfig` — `OpenAPI` Bean 등록, 타이틀/버전 설정
    - _Requirements: 9.1, 9.2, 9.3, 9.4, 10.4_

- [ ] 2. 체크포인트 — 프로젝트 기반 설정 완료
  - `./gradlew build`가 오류 없이 완료되는지 확인한다. 의존성 오류나 컴파일 오류가 있으면 해결 후 진행한다.

---

### Day 2 — 고객 관리, 대출 신청, Dockerfile

- [ ] 3. 고객 관리 도메인 구현
  - [ ] 3.1 `Customer` 엔티티 및 Repository 구현
    - `Customer extends BaseEntity` — id, name, residentRegistrationNumber(UK), annualIncome, phoneNumber, email 필드
    - `CustomerRepository extends JpaRepository<Customer, Long>` — `existsByResidentRegistrationNumber`, `findByResidentRegistrationNumber` 메서드 추가
    - _Requirements: 1.1, 1.2, 1.7_

  - [ ] 3.2 `CustomerRequest`·`CustomerResponse`·`CustomerPageResponse` DTO 구현
    - `CustomerRequest` record — Bean Validation 어노테이션 (`@NotBlank`, `@Size`, `@Pattern(\\d{13})`, `@Min`, `@Max`, `@Email`) 적용
    - `CustomerResponse` record — `residentRegistrationNumber` 마스킹 처리 (`880101-*******` 형식)
    - `CustomerPageResponse` record — content, totalElements, page, size 포함
    - _Requirements: 1.5, 1.6, 1.7_

  - [ ] 3.3 `CustomerService` 구현
    - `registerCustomer` — RRN SHA-256 해시 후 중복 체크, 저장, `CustomerResponse` 반환
    - `getCustomer` — 미존재 시 `ResourceNotFoundException`
    - `getCustomers` — `Pageable`로 페이징 조회 (page 기본 0, size 기본 20 최대 100)
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5_

  - [ ] 3.4 `CustomerController` 구현
    - `POST /api/customers` → 201, `GET /api/customers/{customerId}` → 200, `GET /api/customers` → 200
    - `@Operation`·`@ApiResponse` 어노테이션 적용
    - _Requirements: 1.1, 1.3, 1.5_

  - [ ]* 3.5 `CustomerService` 단위 테스트 작성
    - 중복 RRN 등록 시 `DuplicateResourceException` 발생 검증
    - 존재하지 않는 customerId 조회 시 `ResourceNotFoundException` 발생 검증
    - _Requirements: 1.2, 1.4_

- [ ] 4. 대출 신청 도메인 구현
  - [ ] 4.1 `ApplicationStatus` enum 및 `LoanApplication` 엔티티·Repository 구현
    - `ApplicationStatus` — `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `SUPPLEMENT_REQUESTED`, `CANCELLED`
    - `LoanApplication extends BaseEntity` — customer(ManyToOne LAZY), requestedAmount, loanTermMonths, purpose, applicationStatus, **creditScore(Integer)** 필드 포함
    - 상태 전이 메서드: `startReview()` (SUBMITTED 또는 SUPPLEMENT_REQUESTED → UNDER_REVIEW), `approve()`, `reject()`, `requestSupplement()`, `cancel()` — 허용되지 않은 전이 시 `InvalidStateException`
    - `LoanApplicationRepository` — `findByCustomerId`, `findByCustomerIdAndApplicationStatus` 메서드 추가
    - _Requirements: 2.1, 2.7, 2.8_

  - [ ] 4.2 `LoanApplicationRequest`·`LoanApplicationResponse` DTO 구현
    - `LoanApplicationRequest` — customerId, requestedAmount(`@Min(1) @Max(999_999_999)`), loanTermMonths(`@Min(1) @Max(600)`), purpose(`@Size(max=500)`), creditScore(`@Min(0) @Max(1000)`) 필드
    - `LoanApplicationResponse` — 모든 필드 포함, applicationStatus 포함
    - _Requirements: 2.2_

  - [ ] 4.3 `LoanApplicationService` 구현
    - `createApplication` — customerId 존재 검증, SUBMITTED 상태로 저장
    - `getApplication` — 미존재 시 `ResourceNotFoundException`
    - `getApplicationsByCustomer` — 고객별 목록 조회 (없으면 빈 리스트)
    - `cancelApplication` — SUBMITTED 상태 검증 후 CANCELLED 처리
    - _Requirements: 2.1, 2.3, 2.4, 2.5, 2.6, 2.7, 2.8_

  - [ ] 4.4 `LoanApplicationController` 구현
    - `POST /api/loan-applications` → 201
    - `GET /api/loan-applications/{applicationId}` → 200
    - `GET /api/customers/{customerId}/loan-applications` → 200
    - `DELETE /api/loan-applications/{applicationId}` → 200
    - _Requirements: 2.1, 2.4, 2.6, 2.7_

  - [ ]* 4.5 `LoanApplicationService` 단위 테스트 작성
    - 존재하지 않는 customerId로 신청 시 `ResourceNotFoundException` 검증
    - SUBMITTED 외 상태에서 취소 시 `InvalidStateException` 검증
    - _Requirements: 2.3, 2.8_

- [ ] 5. `Dockerfile` 작성
  - [ ] 5.1 멀티 스테이지 `Dockerfile` 작성
    - Stage 1 (builder): `eclipse-temurin:17-jdk-alpine`, `./gradlew bootJar -x test`
    - Stage 2 (runtime): `eclipse-temurin:17-jre-alpine`, non-root 사용자(`loanflow`) 생성 및 적용
    - `EXPOSE 8080`, `HEALTHCHECK`(`/actuator/health`), `ENTRYPOINT ["java", "-jar", "app.jar"]`
    - _Requirements: 12.1, 12.2, 12.5, 12.6_

- [ ] 6. 체크포인트 — Day 2 완료
  - 고객 등록·조회·목록 API와 대출 신청 API가 `./gradlew test`를 통과하는지 확인한다.

---

### Day 3 — 자동 심사 엔진, ECR 구성

- [ ] 7. 자동 심사 도메인 구현
  - [ ] 7.1 `UnderwritingResultEnum`·`FinalDecision` enum 및 `UnderwritingResult` 엔티티·Repository 구현
    - `UnderwritingResultEnum` — `PASS`, `REVIEW`, `FAIL` (adversity order: FAIL > REVIEW > PASS)
    - `FinalDecision` — `APPROVED`, `REJECTED`, `REQUESTED_SUPPLEMENT`
    - `UnderwritingResult extends BaseEntity` — loanApplication(OneToOne LAZY), dsrRatio, dsrResult, creditScoreResult, recommendedResult, evaluatedAt
    - `UnderwritingResultRepository` — `findByLoanApplicationId` 추가
    - _Requirements: 3.6, 3.8_

  - [ ] 7.2 `AutoUnderwritingEngine` 구현
    - `calculateDsr(BigDecimal annualRepayment, BigDecimal annualIncome)` — `annualIncome ≤ 0`이면 null 반환 (FAIL 처리용), BigDecimal scale=10 HALF_UP
    - `evaluateDsr(BigDecimal dsrRatio)` — null이면 FAIL, ≤40 PASS, ≤50 REVIEW, 초과 FAIL (compareTo 사용)
    - `evaluateCreditScore(int creditScore)` — ≥700 PASS, ≥650 REVIEW, 미만 FAIL
    - `determineRecommendedResult(UnderwritingResultEnum, UnderwritingResultEnum)` — adversity order 기준 더 불리한 결과 반환
    - `calculateAnnualRepayment(BigDecimal pmt, int loanTermMonths)` — `PMT × min(loanTermMonths, 12)`
    - _Requirements: 3.2, 3.3, 3.4, 3.5_

  - [ ] 7.3 `UnderwritingRequest`·`UnderwritingResultResponse` DTO 및 `UnderwritingService` 구현
    - `UnderwritingRequest` record — creditScore(`@Min(0) @Max(1000)`) 필드
    - `UnderwritingService.executeUnderwriting` — 상태 검증 (SUBMITTED 또는 SUPPLEMENT_REQUESTED), DSR·신용점수 심사, `UnderwritingResult` 저장, `LoanApplication` 상태 UNDER_REVIEW 전이 (단일 `@Transactional`)
    - `PmtCalculator`를 주입받아 월 PMT 계산 후 연간 원리금 상환액 산출
    - _Requirements: 3.1, 3.5, 3.6, 3.7, 3.9_

  - [ ] 7.4 `UnderwritingController` 구현
    - `POST /api/loan-applications/{applicationId}/underwriting` → 200
    - `GET /api/loan-applications/{applicationId}/underwriting` → 200 (미존재 시 404)
    - _Requirements: 3.1, 3.7, 3.8, 3.9, 3.10_

  - [ ]* 7.5 `AutoUnderwritingEngine` 단위 테스트 작성
    - DSR 경계값 테스트: 40.00%(PASS), 40.01%(REVIEW), 50.00%(REVIEW), 50.01%(FAIL)
    - annualIncome=0 시 FAIL 검증
    - 신용점수 경계값 테스트: 700(PASS), 699(REVIEW), 650(REVIEW), 649(FAIL)
    - `determineRecommendedResult` 9가지 조합 검증
    - _Requirements: 3.2, 3.3, 3.4, 3.5_

  - [ ]* 7.6 PBT — Property 1: DSR 판정 임계값 일관성
    - jqwik `@Property` 사용, `@ForAll @BigRange(min="0", max="200")` BigDecimal dsrRatio 생성
    - 판정 결과가 임계값 규칙을 항상 만족하는지 검증
    - **Property 1: DSR 판정 임계값 일관성**
    - **Validates: Requirements 3.2**

  - [ ]* 7.7 PBT — Property 2: 신용점수 판정 임계값 일관성
    - `@ForAll @IntRange(min=0, max=1000)` int score 생성
    - 판정 결과가 임계값 규칙을 항상 만족하는지 검증
    - **Property 2: 신용점수 판정 임계값 일관성**
    - **Validates: Requirements 3.3**

  - [ ]* 7.8 PBT — Property 3: 최종 심사 권고 결정의 불리함 보존
    - `@ForAll UnderwritingResultEnum` 두 개를 생성
    - `determineRecommendedResult` 결과가 항상 더 불리한 쪽과 일치하는지 검증
    - **Property 3: 최종 심사 권고 결정의 불리함 보존**
    - **Validates: Requirements 3.4**

- [ ] 8. ECR 리포지토리 구성 (AWS 인프라)
  - [ ] 8.1 Amazon ECR 프라이빗 리포지토리 생성
    - 리포지토리 이름: `loanflow-backend`, 리전: `ap-northeast-2`
    - 이미지 태그 변경 불가(immutable) 설정 활성화
    - 이미지 스캔 on push 활성화
    - _Requirements: 13.1_

- [ ] 9. 체크포인트 — Day 3 완료
  - `./gradlew test`가 PBT를 포함하여 통과하는지 확인한다.

---

### Day 4 — 담당자 승인·심사 이력, VPC·RDS 설계

- [ ] 10. 담당자 결정 도메인 구현
  - [ ] 10.1 `DecisionRecord` 엔티티·Repository 구현
    - `DecisionRecord extends BaseEntity` — loanApplication(ManyToOne LAZY), decidedBy, finalDecision(`@Enumerated`), comment, decidedAt
    - `DecisionRecordRepository` — `findByLoanApplicationIdOrderByDecidedAtAsc` 추가
    - _Requirements: 4.5, 4.8_

  - [ ] 10.2 `DecisionRequest`·`DecisionResponse` DTO 및 `DecisionService` 구현
    - `DecisionRequest` record — `@NotBlank @Size(min=1, max=100)` decidedBy, `@NotNull` finalDecision, `@Size(max=1000)` comment
    - `DecisionService.makeDecision` — 상태 검증(UNDER_REVIEW), `REQUESTED_SUPPLEMENT`일 때 comment 필수 검증, 상태 전이, `DecisionRecord` 저장 (단일 `@Transactional`)
    - `decidedAt`은 요청 처리 시각(`LocalDateTime.now()`)으로 설정
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.7_

  - [ ] 10.3 `DecisionController` 구현
    - `POST /api/loan-applications/{applicationId}/decision` → 200
    - `GET /api/loan-applications/{applicationId}/decisions` → 200 (decidedAt 오름차순)
    - _Requirements: 4.1, 4.8_

  - [ ] 10.4 재심사 경로 연동
    - `UnderwritingService.executeUnderwriting`이 `SUPPLEMENT_REQUESTED` 상태도 허용하도록 수정 (Req 4.9)
    - `LoanApplication.startReview()`가 SUPPLEMENT_REQUESTED → UNDER_REVIEW 전이를 처리하는지 확인
    - _Requirements: 4.9_

  - [ ]* 10.5 `DecisionService` 단위 테스트 작성
    - UNDER_REVIEW 외 상태에서 결정 시 `InvalidStateException` 검증
    - `REQUESTED_SUPPLEMENT` 선택 시 comment 없으면 예외 발생 검증
    - _Requirements: 4.6, 4.4_

- [ ] 11. VPC·RDS 설계 및 생성 (AWS 인프라)
  - [ ] 11.1 VPC 및 서브넷·보안 그룹 구성
    - VPC `10.0.0.0/16`, Public Subnet `10.0.1.0/24`, Private Subnet `10.0.2.0/24` 생성
    - Internet Gateway 연결 (Public Subnet), NAT Gateway 생성 (Public Subnet)
    - `sg-alb` (인바운드 TCP 80 anywhere), `sg-ecs` (인바운드 TCP 8080 from sg-alb), `sg-rds` (인바운드 TCP 3306 from sg-ecs) 보안 그룹 생성
    - _Requirements: 13.4, 13.5, 14.1, 14.2, 17.2_

  - [ ] 11.2 Amazon RDS for MySQL 8.0 인스턴스 생성
    - 인스턴스 클래스 `db.t3.micro`, Private Subnet 배치, 퍼블릭 접근성 비활성화
    - 보안 그룹 `sg-rds` 연결, 백업 보존 7일
    - `loanflow` 데이터베이스 생성
    - _Requirements: 14.1, 14.2_

  - [ ] 11.3 AWS Secrets Manager 시크릿 생성
    - `loanflow/db` 시크릿에 `url`, `username`, `password` 키 저장
    - `loanflow/app` 시크릿에 `security_username`, `security_password` 키 저장
    - _Requirements: 14.3, 17.4_

- [ ] 12. 체크포인트 — Day 4 완료
  - 담당자 결정 API와 재심사 흐름이 `./gradlew test`를 통과하는지 확인한다.

---

### Day 5 — 대출 실행, 상환 스케줄, ECS Fargate·ALB

- [ ] 13. `PmtCalculator` 및 대출 실행 도메인 구현
  - [ ] 13.1 `PmtCalculator` 구현
    - `calculate(BigDecimal principal, BigDecimal annualInterestRate, int termMonths)` — r=0 시 P/n, r>0 시 PMT 공식 (BigDecimal scale=10 HALF_UP, 최종 scale=2 HALF_UP)
    - `generateSchedule(BigDecimal principal, BigDecimal annualInterestRate, int termMonths, LocalDate executionDate)` — 회차별 interestPortion/principalPortion/remainingPrincipal 계산, 마지막 회차 원금 잔여분 조정 (remainingPrincipal=0 보장)
    - 납기일 계산: `executionDate.plusMonths(k)` 후 day 없으면 월말 처리 (`YearMonth.lengthOfMonth()` 활용)
    - _Requirements: 6.2, 6.3, 6.4_

  - [ ] 13.2 `ExecutionStatus` enum·`LoanExecution` 엔티티·Repository 구현
    - `ExecutionStatus` — `EXECUTED`, `CANCELLED`
    - `LoanExecution extends BaseEntity` — loanApplication(OneToOne LAZY, UK), executedAmount, interestRate, executionStatus, executedAt
    - `LoanExecutionRepository` — `findByLoanApplicationId`, `existsByLoanApplicationId` 추가
    - _Requirements: 5.1, 5.2_

  - [ ] 13.3 `LoanExecutionRequest`·`LoanExecutionResponse` DTO 및 `LoanExecutionService` 구현
    - `LoanExecutionRequest` — `@Min(1) @Max(999_999_999_999)` executedAmount, `@DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer=3, fraction=2)` interestRate
    - `LoanExecutionService.executeLoan` — APPROVED 상태 검증, 중복 실행 체크, `LoanExecution` 저장 → `RepaymentScheduleService.generateSchedule` 호출 (단일 `@Transactional`)
    - `executedAt` = `LocalDateTime.now()`
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5, 5.6_

  - [ ] 13.4 `LoanExecutionController` 구현
    - `POST /api/loan-applications/{applicationId}/execution` → 201
    - `GET /api/loan-applications/{applicationId}/execution` → 200 (미존재 시 404)
    - _Requirements: 5.1, 5.7, 5.8_

- [ ] 14. 상환 스케줄 도메인 구현
  - [ ] 14.1 `ScheduleStatus` enum·`RepaymentSchedule` 엔티티·Repository 구현
    - `ScheduleStatus` — `PENDING`, `PAID`, `OVERDUE`
    - `RepaymentSchedule extends BaseEntity` — loanExecution(ManyToOne LAZY), installmentNumber, dueDate(`LocalDate`), scheduledAmount, principalPortion, interestPortion, remainingPrincipal, scheduleStatus
    - `markPaid()`, `markOverdue()` 상태 전이 메서드 구현
    - `RepaymentScheduleRepository` — `findByLoanExecutionIdOrderByInstallmentNumberAsc`, `findByLoanExecutionIdAndId`, `findByDueDateBeforeAndScheduleStatus` 추가
    - _Requirements: 6.3, 8.1_

  - [ ] 14.2 `RepaymentScheduleService` 구현
    - `generateSchedule(LoanExecution execution)` — `PmtCalculator.generateSchedule` 호출 후 `RepaymentSchedule` 엔티티 목록 생성 및 `saveAll`
    - `getSchedules(Long executionId)` — `LoanExecution` 존재 검증 후 오름차순 조회
    - _Requirements: 6.1, 6.5, 6.6_

  - [ ] 14.3 `RepaymentScheduleResponse` DTO 및 조회 API 구현
    - `RepaymentScheduleResponse` record — 모든 필드 (scheduleStatus, dueDate 포함)
    - `GET /api/loan-executions/{executionId}/repayment-schedules` → 200 (executionId 미존재 시 404)
    - _Requirements: 6.5, 8.4, 8.5_

  - [ ]* 14.4 PBT — Property 4: 상환 스케줄 원금 합계 보존
    - `@ForAll` principal(1~999_999_999), annualRate(0.01~30.00), termMonths(1~600) 조합 생성
    - 모든 회차 `principalPortion` 합계 == 원금 P 검증
    - **Property 4: 상환 스케줄 원금 합계 보존**
    - **Validates: Requirements 6.2, 6.4**

  - [ ]* 14.5 PBT — Property 5: 마지막 회차 잔여 원금 소진
    - `@ForAll` principal, annualRate(0.00~30.00), termMonths 조합 생성
    - 마지막 회차 `remainingPrincipal` == `BigDecimal.ZERO` 검증
    - **Property 5: 마지막 회차 잔여 원금 소진**
    - **Validates: Requirements 6.4**

  - [ ]* 14.6 PBT — Property 6: 무이자 대출 PMT의 균등성
    - `@ForAll` principal, termMonths 조합 (annualRate=0)으로 스케줄 생성
    - 마지막 회차 제외 모든 회차 `scheduledAmount` 동일 검증, 전체 합계 == 원금 P 검증
    - **Property 6: 무이자 대출 PMT의 균등성**
    - **Validates: Requirements 6.2**

- [ ] 15. ECS Fargate 및 ALB 구성 (AWS 인프라)
  - [ ] 15.1 ECS 클러스터·Task Definition·서비스 생성
    - ECS 클러스터 `loanflow-cluster` (Fargate) 생성
    - Task Definition `loanflow-backend` — `awsvpc` 네트워크, 256 CPU/512 MB, 컨테이너 포트 8080
    - `SPRING_PROFILES_ACTIVE=prod`, Secrets Manager 시크릿(`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) 환경변수 주입
    - `awslogs` 로그 드라이버 → CloudWatch Logs `/ecs/loanflow` 그룹 연결
    - ECS 서비스 `loanflow-service` — Private Subnet 배치, `sg-ecs` 연결, 최소 1 태스크
    - _Requirements: 13.2, 13.5, 13.7, 16.1_

  - [ ] 15.2 ALB 및 타겟 그룹 생성
    - ALB `loanflow-alb` — Public Subnet, `sg-alb` 연결
    - 타겟 그룹 — 프로토콜 HTTP, 포트 8080, 헬스체크 경로 `/actuator/health`
    - ALB 리스너 HTTP:80 → 타겟 그룹 포워딩
    - _Requirements: 13.3, 13.6_

  - [ ] 15.3 IAM 역할 생성
    - `loanflow-ecs-execution-role` — ECR 풀, CloudWatch 로그, Secrets Manager GetSecretValue 권한
    - `loanflow-ecs-task-role` — 최소 권한 (MVP에서는 빈 정책)
    - _Requirements: 13.2, 14.3, 14.4, 17.5_

- [ ] 16. 체크포인트 — Day 5 완료
  - 대출 실행 API를 호출하면 상환 스케줄이 자동 생성되는지 `./gradlew test`로 검증한다.
  - PBT(Property 4~6)가 통과하는지 확인한다.

---

### Day 6 — 상환 처리, 연체 관리, 단위·통합 테스트, CI/CD

- [ ] 17. 상환 처리 및 연체 관리 도메인 구현
  - [ ] 17.1 `RepaymentRecord` 엔티티·Repository 구현
    - `RepaymentRecord extends BaseEntity` — repaymentSchedule(OneToOne LAZY), repaidAmount, repaymentMethod, repaidAt
    - `RepaymentRecordRepository` — `findByRepaymentScheduleId`, `findByRepaymentSchedule_LoanExecutionIdOrderByRepaidAtAsc` 추가
    - _Requirements: 7.2, 7.8_

  - [ ] 17.2 `RepaymentRequest`·`RepaymentResponse` DTO 및 `RepaymentService` 구현
    - `RepaymentRequest` record — `@NotNull @DecimalMin("0.01") @Digits(integer=13, fraction=2)` repaidAmount, `@NotBlank` repaymentMethod, `@NotNull` scheduleId
    - `RepaymentService.processRepayment` — executionId 존재 검증, 스케줄 조회, PAID 상태 중복 거부(409), 금액 불일치 거부(400), `RepaymentRecord` 저장 + 스케줄 PAID 전이 (단일 `@Transactional`)
    - `repaidAt` = `LocalDateTime.now()`
    - _Requirements: 7.1, 7.2, 7.3, 7.4, 7.5, 7.6, 7.7, 7.9_

  - [ ] 17.3 `RepaymentController` 구현
    - `POST /api/loan-executions/{executionId}/repayments` → 200
    - `GET /api/loan-executions/{executionId}/repayments` → 200 (repaidAt 오름차순)
    - _Requirements: 7.1, 7.8_

  - [ ] 17.4 `OverdueService` 및 `AdminController` 구현
    - `OverdueService.checkAndMarkOverdue` — `dueDate < 현재 날짜 AND scheduleStatus = PENDING` 조건으로 일괄 `OVERDUE` 변경, 변경 건수 반환 (`@Transactional`)
    - `OverdueCheckResponse` record — updatedCount 필드
    - `AdminController` — `POST /api/admin/overdue-check` → 200
    - _Requirements: 8.1, 8.2, 8.3, 8.6_

  - [ ]* 17.5 `RepaymentService` 단위 테스트 작성
    - PAID 스케줄 중복 상환 시 `InvalidStateException` 검증
    - repaidAmount ≠ scheduledAmount 시 오류 응답 검증
    - executionId 미존재 시 `ResourceNotFoundException` 검증
    - _Requirements: 7.4, 7.6, 7.7_

- [ ] 18. 주요 통합 테스트 작성
  - [ ] 18.1 `CustomerApiIntegrationTest` 작성
    - `@SpringBootTest` + `MockMvc` + H2, `application-test.properties` 적용
    - 고객 등록 → 조회 흐름, 중복 RRN 409, 유효성 실패 400 시나리오
    - _Requirements: 1.1, 1.2, 1.3, 1.6_

  - [ ] 18.2 `LoanApplicationApiIntegrationTest` 작성
    - 신청 등록 → 조회 → 취소 흐름, 고객 미존재 404, 상태 위반 409 시나리오
    - _Requirements: 2.1, 2.3, 2.7, 2.8_

  - [ ] 18.3 `UnderwritingApiIntegrationTest` 작성
    - 자동심사 실행 → 결과 조회, 재심사 흐름, 상태 위반 409 시나리오
    - _Requirements: 3.1, 3.7, 3.9_

  - [ ] 18.4 `DecisionApiIntegrationTest` 작성
    - 승인/반려/보완 각 경로, comment 미포함 거부, 이력 조회 시나리오
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.8_

  - [ ] 18.5 `LoanExecutionApiIntegrationTest` 작성
    - 대출 실행 → 스케줄 자동 생성, 중복 실행 409, 상태 위반 409 시나리오
    - _Requirements: 5.1, 5.4, 5.5_

  - [ ] 18.6 `RepaymentApiIntegrationTest` 작성
    - 상환 처리, 금액 불일치 400, OVERDUE 상환, PAID 중복 거부 409 시나리오
    - _Requirements: 7.1, 7.4, 7.6_

  - [ ] 18.7 `OverdueCheckApiIntegrationTest` 작성
    - 연체 처리 건수 반환, PENDING → OVERDUE 전이, 트랜잭션 원자성 시나리오
    - _Requirements: 8.1, 8.2, 8.3_

  - [ ] 18.8 `SecurityIntegrationTest` 작성
    - 비인증 요청 401, Swagger 경로 허용 시나리오
    - _Requirements: 9.1, 9.3, 9.4_

- [ ] 19. GitHub Actions CI/CD 워크플로우 구현
  - [ ] 19.1 CI 워크플로우 `.github/workflows/pr-check.yml` 작성
    - 트리거: `pull_request → main`, `actions/setup-java@v4` Java 17 temurin
    - `./gradlew test --no-daemon`, 테스트 리포트 아티팩트 업로드
    - _Requirements: 15.1, 15.6_

  - [ ] 19.2 CD 워크플로우 `.github/workflows/deploy.yml` 작성
    - 트리거: `push → main`, `permissions: id-token: write, contents: read`
    - `aws-actions/configure-aws-credentials@v4` OIDC `role-to-assume` 설정
    - Docker 빌드 → ECR Push (태그: `${{ github.sha }}`) → ECS Task Definition 업데이트 → ECS 서비스 롤링 배포
    - `wait-for-service-stability: true`, 타임아웃 10분 초과 시 실패 처리
    - _Requirements: 15.2, 15.3, 15.4, 15.5, 15.7_

  - [ ] 19.3 IAM OIDC Provider 및 `github-actions-role` 생성
    - IAM Identity Provider `token.actions.githubusercontent.com` 등록
    - `github-actions-role` — 신뢰 정책에 `repo:OWNER/loanflow:ref:refs/heads/main` 조건 적용
    - 권한: ECR Push/Pull, ECS 업데이트, `iam:PassRole` (execution-role, task-role 한정)
    - _Requirements: 15.3, 17.1, 17.3, 17.6_

- [ ] 20. 체크포인트 — Day 6 완료
  - `./gradlew test`로 전체 단위 테스트·통합 테스트·PBT가 통과하는지 확인한다.

---

### Day 7 — 전체 생명주기 통합 테스트, CloudWatch, 배포 검증, README

- [ ] 21. 전체 생명주기 통합 테스트 작성
  - [ ] 21.1 `LoanLifecycleIntegrationTest` 작성
    - 고객 등록 → 대출 신청 → 자동심사 → 담당자 승인 → 대출 실행 → 상환 스케줄 조회 → 상환 처리(2회차) → 연체 처리 → 연체 상환 흐름을 단일 테스트 클래스에서 순차 검증
    - _Requirements: 11.6_

  - [ ]* 21.2 `PmtCalculator` 단위 테스트 작성
    - r=0 케이스 (PMT = P/n), r>0 케이스 PMT 공식 검증
    - 마지막 회차 remainingPrincipal=0 검증
    - 납기일 월말 처리 (1월 31일 → 2월 28/29일) 검증
    - _Requirements: 6.2, 6.3, 6.4_

- [ ] 22. CloudWatch 로깅 및 운영 설정
  - [ ] 22.1 로그 포맷 및 요청 ID 설정
    - `application.properties`에 `logging.pattern.console` 패턴 추가 (requestId MDC 포함)
    - `GlobalExceptionHandler`에서 오류 발생 시 status, path, message를 ERROR 레벨로 로그 출력
    - `management.endpoints.web.exposure.include=health` 설정 확인
    - _Requirements: 16.2, 16.4, 16.5_

  - [ ] 22.2 CloudWatch Logs 그룹 생성 및 로그 드라이버 연동 확인
    - CloudWatch Logs 그룹 `/ecs/loanflow` 보존 기간 30일로 생성
    - ECS Task Definition `awslogs` 드라이버 설정 (`awslogs-group`, `awslogs-region`, `awslogs-stream-prefix`) 확인
    - _Requirements: 16.1_

- [ ] 23. 배포 검증 및 README 작성
  - [ ] 23.1 프로덕션 배포 검증
    - `main` 브랜치 Push 후 GitHub Actions CD 워크플로우 실행 확인
    - ALB DNS로 `GET /actuator/health` → 200 응답 확인
    - `GET /v3/api-docs` Swagger 문서 접근 가능 확인 (인증 없이)
    - `POST /api/customers` Basic 인증으로 고객 등록 E2E 확인
    - _Requirements: 15.4, 15.5, 16.3_

  - [ ] 23.2 `README.md` 작성
    - 프로젝트 개요, 기술 스택, 로컬 실행 방법 (`./gradlew bootRun --args='--spring.profiles.active=local'`)
    - API 엔드포인트 목록 및 Swagger 접근 경로
    - AWS 인프라 구성도 (텍스트 기반), 환경변수 목록
    - CI/CD 파이프라인 설명
    - _Requirements: 15.6_

- [ ] 24. 최종 체크포인트
  - `./gradlew test`가 오류 없이 완료되고, 프로덕션 배포 환경에서 `/actuator/health`가 200을 반환하면 완료한다.

---

## Notes

- `*` 표시 태스크는 선택 항목으로 MVP 속도를 높이기 위해 건너뛸 수 있다. 단 PBT 태스크는 핵심 금융 로직(DSR, PMT) 검증에 필수이므로 가급적 완료를 권장한다.
- AWS 인프라 태스크(8.1, 11.1~11.3, 15.1~15.3, 19.3, 22.2, 23.1)는 실제 AWS 계정과 비용이 필요하다. 로컬 검증은 H2 프로파일로 수행한다.
- `creditScore`는 심사 요청 시 `UnderwritingRequest` 본문에 포함하여 수신하는 방식을 채택한다 (design.md 설계 결정 준수).
- `residentRegistrationNumber` SHA-256 해시는 `CustomerService.registerCustomer` 내에서 처리하고, `CustomerResponse`에서는 앞 6자리 + `-*******` 마스킹 형식으로 반환한다.
- 모든 금액 계산은 `BigDecimal`을 사용하고, 나눗셈 scale은 최소 10 이상으로 설정한 뒤 최종 출력 시 scale=2 HALF_UP으로 반올림한다.
- `application-local.properties`의 Spring Security 비밀번호는 로컬 기본값(`admin123`)을 사용하고, 운영은 Secrets Manager에서 주입한다.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "1.3", "1.4"] },
    { "id": 2, "tasks": ["3.1", "3.2", "4.1", "4.2"] },
    { "id": 3, "tasks": ["3.3", "4.3", "5.1"] },
    { "id": 4, "tasks": ["3.4", "3.5", "4.4", "4.5"] },
    { "id": 5, "tasks": ["7.1", "7.2", "7.3", "8.1"] },
    { "id": 6, "tasks": ["7.4", "7.5", "7.6", "7.7", "7.8"] },
    { "id": 7, "tasks": ["10.1", "13.1"] },
    { "id": 8, "tasks": ["10.2", "10.3", "10.4", "13.2", "13.3"] },
    { "id": 9, "tasks": ["10.5", "13.4", "14.1", "11.1"] },
    { "id": 10, "tasks": ["14.2", "14.3", "11.2", "11.3"] },
    { "id": 11, "tasks": ["14.4", "14.5", "14.6", "15.1", "15.2", "15.3"] },
    { "id": 12, "tasks": ["17.1", "17.2"] },
    { "id": 13, "tasks": ["17.3", "17.4", "17.5"] },
    { "id": 14, "tasks": ["18.1", "18.2", "18.3", "18.4", "18.5", "18.6", "18.7", "18.8"] },
    { "id": 15, "tasks": ["19.1", "19.2", "19.3"] },
    { "id": 16, "tasks": ["21.1", "21.2", "22.1", "22.2"] },
    { "id": 17, "tasks": ["23.1", "23.2"] }
  ]
}
```
