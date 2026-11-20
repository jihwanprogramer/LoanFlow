# Requirements Document

## Introduction

LoanFlow는 Java 17과 Spring Boot 기반의 금융권 여신심사 및 대출 사후관리 백엔드 시스템이다.
고객 등록부터 대출 신청, 자동 심사, 담당자 승인, 대출 실행, 원리금균등상환 스케줄 생성, 상환 처리, 연체 관리까지의 전체 대출 생명주기를 REST API로 제공한다.
프론트엔드 없이 REST API만 개발하며, 금융 거래의 정확성·안정성·추적 가능성을 최우선으로 한다.

### 개발 일정 (7일)

- 1일차: 요구사항, 설계, 프로젝트 설정 및 도메인 설계
- 2일차: 고객 관리, 대출 신청, Dockerfile 작성
- 3일차: 자동 심사 엔진, ECR 리포지토리 구성
- 4일차: 담당자 승인, 심사 이력, VPC 및 RDS 구성
- 5일차: 대출 실행, 상환 스케줄, ECS Fargate 및 ALB 구성
- 6일차: 상환, 연체 관리, 테스트, GitHub Actions CI/CD 구성
- 7일차: 통합 테스트, CloudWatch 로그 설정, 배포 검증, README 작성

기존 금융 업무 기능을 우선순위로 유지하고 AWS 요구사항을 추가한다.

---

## Glossary

- **LoanFlow_System**: 본 프로젝트 전체 백엔드 시스템
- **Customer**: 대출을 신청하는 금융 고객. `Customer` 엔티티로 관리
- **LoanApplication**: 고객이 제출한 대출 신청 건. `LoanApplication` 엔티티로 관리
- **AutoUnderwriting_Engine**: DSR과 신용점수를 기반으로 자동 심사를 수행하는 컴포넌트
- **Underwriter**: 자동 심사 결과를 검토하고 최종 승인·반려·보완 요청을 처리하는 담당자
- **LoanExecution**: 승인된 대출 신청에 대해 실제 대출을 집행하는 행위. `LoanExecution` 엔티티로 관리
- **RepaymentSchedule**: 원리금균등상환 방식으로 생성된 월별 상환 계획. `RepaymentSchedule` 엔티티로 관리
- **RepaymentRecord**: 실제로 처리된 상환 내역. `RepaymentRecord` 엔티티로 관리
- **DSR** (Debt Service Ratio): 연간 소득 대비 연간 원리금 상환 부담 비율 (단위: %)
- **Credit_Score**: 고객의 신용도를 나타내는 점수 (0~1000점)
- **Underwriting_Result**: 자동 심사의 단계별 결과. `PASS`, `REVIEW`, `FAIL` 중 하나
- **Final_Decision**: 담당자가 내리는 최종 결정. `APPROVED`, `REJECTED`, `REQUESTED_SUPPLEMENT` 중 하나
- **ApplicationStatus**: `LoanApplication`의 상태. `SUBMITTED`, `UNDER_REVIEW`, `APPROVED`, `REJECTED`, `SUPPLEMENT_REQUESTED`, `CANCELLED` 중 하나
- **ExecutionStatus**: `LoanExecution`의 상태. `EXECUTED`, `CANCELLED` 중 하나
- **ScheduleStatus**: `RepaymentSchedule`의 상태. `PENDING`, `PAID`, `OVERDUE` 중 하나
- **PMT**: 원리금균등상환 방식에서 매월 납부하는 고정 금액 (원금 + 이자)
- **ECR** (Elastic Container Registry): AWS에서 제공하는 Docker 이미지 저장소
- **ECS** (Elastic Container Service): AWS에서 제공하는 컨테이너 오케스트레이션 서비스
- **Fargate**: 서버리스 컨테이너 실행 엔진. ECS와 함께 사용하며 EC2 인스턴스 관리 불필요
- **ALB** (Application Load Balancer): HTTP/HTTPS 트래픽을 ECS 태스크로 분산하는 AWS 로드 밸런서
- **RDS** (Relational Database Service): AWS에서 제공하는 관리형 관계형 데이터베이스 서비스
- **VPC** (Virtual Private Cloud): AWS 내 격리된 가상 네트워크
- **Secrets Manager**: AWS에서 제공하는 비밀 정보(DB 자격증명 등) 관리 서비스
- **IAM** (Identity and Access Management): AWS 리소스 접근 권한을 관리하는 서비스
- **OIDC** (OpenID Connect): GitHub Actions에서 AWS IAM 역할을 Keyless 방식으로 인증하는 프로토콜
- **CloudWatch**: AWS 로그 수집 및 모니터링 서비스
- **Task Definition**: ECS에서 컨테이너 실행 방식(이미지, 메모리, 환경변수 등)을 정의하는 단위

---

## Requirements

### Requirement 1: 고객 등록 및 조회

**User Story:** As a 금융 담당자, I want 고객을 시스템에 등록하고 조회할 수 있는 API, so that 대출 신청과 연계할 수 있는 고객 정보를 관리할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/customers` 요청이 유효한 고객 정보와 함께 수신되면, THE LoanFlow_System SHALL 고객을 데이터베이스에 저장하고 생성된 `CustomerDTO` 정보를 HTTP 201과 함께 반환한다.
2. IF `POST /api/customers` 요청에서 동일한 `residentRegistrationNumber`를 가진 고객이 이미 존재하면, THEN THE LoanFlow_System SHALL 중복 등록임을 나타내는 오류 메시지와 함께 HTTP 409를 반환한다.
3. WHEN `GET /api/customers/{customerId}` 요청이 수신되면, THE LoanFlow_System SHALL 해당 `customerId`에 대응하는 `CustomerDTO`를 HTTP 200과 함께 반환한다.
4. IF `GET /api/customers/{customerId}` 요청에서 해당 `customerId`가 존재하지 않으면, THEN THE LoanFlow_System SHALL 고객을 찾을 수 없음을 나타내는 오류 메시지와 함께 HTTP 404를 반환한다.
5. WHEN `GET /api/customers` 요청이 수신되면, THE LoanFlow_System SHALL 등록된 전체 고객 목록을 페이지 번호(`page`, 0부터 시작)와 페이지 크기(`size`, 기본값 20, 최대 100)를 쿼리 파라미터로 받아 해당 페이지의 고객 목록과 전체 고객 수를 함께 반환한다.
6. IF `POST /api/customers` 요청에서 아래 유효성 조건 중 하나라도 위반되면, THEN THE LoanFlow_System SHALL 위반된 필드명과 위반 사유를 나타내는 오류 메시지와 함께 HTTP 400을 반환한다: `name`은 1자 이상 100자 이하의 비어있지 않은 문자열, `residentRegistrationNumber`는 13자리 숫자 문자열, `annualIncome`은 0 이상 9,999,999,999 이하의 정수, `phoneNumber`는 10자 이상 11자 이하의 숫자 문자열, `email`은 RFC 5321 표준의 이메일 형식.
7. THE LoanFlow_System SHALL `Customer` 엔티티를 외부에 직접 노출하지 않고 `CustomerDTO`를 통해 모든 API 응답을 반환한다.

---

### Requirement 2: 대출 신청 및 신청 내역 관리

**User Story:** As a 고객, I want 대출을 신청하고 신청 내역을 조회할 수 있는 API, so that 대출 프로세스를 시작하고 진행 상태를 확인할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/loan-applications` 요청이 유효한 신청 정보와 함께 수신되면, THE LoanFlow_System SHALL `LoanApplication`을 `SUBMITTED` 상태로 저장하고 HTTP 201과 함께 반환한다.
2. WHEN `POST /api/loan-applications` 요청이 수신되면, THE LoanFlow_System SHALL `customerId`, `requestedAmount`, `loanTermMonths`, `purpose` 필드의 유효성을 검증하며, `customerId`가 null이거나 빈 값인 경우, `requestedAmount`가 1 미만이거나 999,999,999 초과인 경우, `loanTermMonths`가 1 미만이거나 600 초과인 경우, `purpose`가 null이거나 빈 값이거나 500자를 초과하는 경우 HTTP 400을 반환한다.
3. IF `LoanApplication` 생성 요청에서 해당 `customerId`가 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환한다.
4. WHEN `GET /api/loan-applications/{applicationId}` 요청이 수신되면, THE LoanFlow_System SHALL 해당 `LoanApplication`을 조회하여 HTTP 200과 함께 반환한다.
5. IF `GET /api/loan-applications/{applicationId}` 요청에서 해당 `applicationId`가 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환한다.
6. WHEN `GET /api/customers/{customerId}/loan-applications` 요청이 수신되면, THE LoanFlow_System SHALL 해당 고객의 전체 `LoanApplication` 목록을 HTTP 200과 함께 반환하며, 신청 내역이 없는 경우 빈 배열을 반환한다.
7. WHEN `DELETE /api/loan-applications/{applicationId}` 요청이 수신되고 해당 신청의 `ApplicationStatus`가 `SUBMITTED`이면, THE LoanFlow_System SHALL `ApplicationStatus`를 `CANCELLED`로 변경하고 HTTP 200을 반환한다.
8. IF `LoanApplication`의 `ApplicationStatus`가 `SUBMITTED`가 아닌 상태에서 취소 요청이 수신되면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 취소를 거부한다.

---

### Requirement 3: DSR 및 신용점수 기반 자동 심사

**User Story:** As a 금융 담당자, I want 대출 신청에 대해 DSR과 신용점수를 기반으로 자동 심사를 실행하는 API, so that 심사 기준을 일관되게 적용하고 담당자 검토 부담을 줄일 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/loan-applications/{applicationId}/underwriting` 요청이 수신되고 해당 `ApplicationStatus`가 `SUBMITTED`이면, THE AutoUnderwriting_Engine SHALL 자동 심사를 수행하고 `ApplicationStatus`를 `UNDER_REVIEW`로 변경한다.
2. THE AutoUnderwriting_Engine SHALL DSR 심사 기준을 다음과 같이 적용한다: DSR 40% 이하이면 `PASS`, 40% 초과 50% 이하이면 `REVIEW`, 50% 초과이면 `FAIL`로 판정한다.
3. THE AutoUnderwriting_Engine SHALL 신용점수 심사 기준을 다음과 같이 적용한다: `creditScore` 700점 이상이면 `PASS`, 650점 이상 699점 이하이면 `REVIEW`, 650점 미만이면 `FAIL`로 판정한다.
4. THE AutoUnderwriting_Engine SHALL DSR 심사 결과와 신용점수 심사 결과 중 더 불리한 결과를 최종 심사 권고 결과(`recommendedResult`)로 결정한다. 불리한 순서는 `FAIL` > `REVIEW` > `PASS`이다.
5. THE AutoUnderwriting_Engine SHALL DSR 계산에 `BigDecimal`을 사용하며, 연간 원리금 상환액을 고객의 `annualIncome`으로 나누어 산출하고, `annualIncome`이 0이거나 음수인 경우 DSR 결과를 `FAIL`로 판정한다.
6. THE LoanFlow_System SHALL 자동 심사 결과를 `UnderwritingResult` 엔티티에 `dsrRatio`, `dsrResult`, `creditScoreResult`, `recommendedResult`, `evaluatedAt` 필드와 함께 저장한다.
7. IF 자동 심사 요청에서 해당 `ApplicationStatus`가 `SUBMITTED`가 아니면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 심사 실행을 거부한다.
8. WHEN `GET /api/loan-applications/{applicationId}/underwriting` 요청이 수신되면, THE LoanFlow_System SHALL 해당 신청의 심사 결과를 조회하여 반환한다.
9. IF `POST /api/loan-applications/{applicationId}/underwriting` 요청에서 `applicationId`에 해당하는 대출 신청이 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환한다.
10. IF `GET /api/loan-applications/{applicationId}/underwriting` 요청에서 해당 신청의 심사 결과가 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환한다.

---

### Requirement 4: 담당자 승인·반려·보완 요청

**User Story:** As a Underwriter, I want 자동 심사 결과를 검토하고 최종 결정을 내릴 수 있는 API, so that 자동 심사 권고를 참고하면서 최종 대출 승인 여부를 결정할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/loan-applications/{applicationId}/decision` 요청이 수신되고 `ApplicationStatus`가 `UNDER_REVIEW`이면, THE LoanFlow_System SHALL 담당자의 `finalDecision`(`APPROVED`, `REJECTED`, `REQUESTED_SUPPLEMENT`) 및 필수 필드 `decidedBy`(1자 이상 100자 이하)를 포함한 요청 본문을 처리한다.
2. WHEN `finalDecision`이 `APPROVED`이면, THE LoanFlow_System SHALL `ApplicationStatus`를 `APPROVED`로 변경한다.
3. WHEN `finalDecision`이 `REJECTED`이면, THE LoanFlow_System SHALL `ApplicationStatus`를 `REJECTED`로 변경한다.
4. WHEN `finalDecision`이 `REQUESTED_SUPPLEMENT`이면, THE LoanFlow_System SHALL `ApplicationStatus`를 `SUPPLEMENT_REQUESTED`로 변경하고, `comment` 필드가 비어 있으면 오류를 반환하여 처리를 거부한다.
5. THE LoanFlow_System SHALL 담당자 결정 내용을 `DecisionRecord` 엔티티에 `decidedBy`, `finalDecision`, `comment`(최대 1000자), `decidedAt`(요청 처리 시각 기준) 필드와 함께 저장하여 추적 가능성을 보장한다.
6. IF `ApplicationStatus`가 `UNDER_REVIEW`가 아닌 상태에서 담당자 결정 요청이 수신되면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 처리를 거부한다.
7. IF `decidedBy`가 누락되거나 1자 미만이거나 100자를 초과하거나, `finalDecision`이 `APPROVED`, `REJECTED`, `REQUESTED_SUPPLEMENT` 외의 값인 경우, THEN THE LoanFlow_System SHALL HTTP 400을 반환하고 처리를 거부한다.
8. WHEN `GET /api/loan-applications/{applicationId}/decisions` 요청이 수신되면, THE LoanFlow_System SHALL 해당 신청의 전체 담당자 결정 이력을 `decidedAt` 오름차순으로 정렬하여 반환한다.
9. WHEN `ApplicationStatus`가 `SUPPLEMENT_REQUESTED`인 신청에 대해 `POST /api/loan-applications/{applicationId}/underwriting` 요청이 수신되면, THE AutoUnderwriting_Engine SHALL 재심사를 수행하고 `ApplicationStatus`를 `UNDER_REVIEW`로 변경한다.

---

### Requirement 5: 대출 실행

**User Story:** As a 금융 담당자, I want 승인된 대출 신청에 대해 대출을 실행하는 API, so that 고객에게 실제 대출금을 지급하는 절차를 시스템에 기록할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/loan-applications/{applicationId}/execution` 요청이 수신되고 `ApplicationStatus`가 `APPROVED`이면, THE LoanFlow_System SHALL `LoanExecution`을 생성하고 `ExecutionStatus`를 `EXECUTED`로 저장하고 HTTP 201을 반환한다.
2. WHEN `LoanExecution`이 생성되면, THE LoanFlow_System SHALL `executedAmount`(1 이상 999,999,999,999 이하의 정수, 단위: 원), `interestRate`(0.00 이상 100.00 이하, 소수점 둘째 자리까지), `executedAt`(요청 처리 시각, ISO 8601 형식) 필드를 기록한다.
3. IF `executedAmount` 또는 `interestRate`가 누락되거나 허용 범위를 벗어나면, THEN THE LoanFlow_System SHALL HTTP 400을 반환하고 어느 필드가 유효하지 않은지 나타내는 오류 메시지를 반환하며 `LoanExecution`을 생성하지 않는다.
4. IF `ApplicationStatus`가 `APPROVED`가 아닌 상태에서 대출 실행 요청이 수신되면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 실행을 거부하며 `LoanExecution`을 생성하지 않는다.
5. IF 동일한 `LoanApplication`에 대해 이미 `LoanExecution`이 존재하면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 중복 실행을 방지하며 기존 `LoanExecution`을 변경하지 않는다.
6. IF `applicationId`에 해당하는 `LoanApplication`이 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환하고 `LoanExecution`을 생성하지 않는다.
7. WHEN `GET /api/loan-applications/{applicationId}/execution` 요청이 수신되고 해당 `LoanExecution`이 존재하면, THE LoanFlow_System SHALL `executedAmount`, `interestRate`, `executedAt`, `ExecutionStatus`를 포함한 대출 실행 정보를 HTTP 200과 함께 반환한다.
8. IF `GET /api/loan-applications/{applicationId}/execution` 요청이 수신되었으나 해당 `LoanExecution`이 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404를 반환한다.

---

### Requirement 6: 원리금균등상환 스케줄 생성

**User Story:** As a 금융 담당자, I want 대출 실행 즉시 원리금균등상환 스케줄이 자동으로 생성되는 기능, so that 고객이 매월 납부해야 할 금액과 일정을 명확히 확인할 수 있다.

#### Acceptance Criteria

1. WHEN 대출 실행(`LoanExecution` 생성)이 완료되면, THE LoanFlow_System SHALL 원리금균등상환 방식으로 `loanTermMonths` 개수만큼의 `RepaymentSchedule` 항목을 자동으로 생성하며, `loanTermMonths`는 1 이상 600 이하의 정수이어야 한다.
2. THE LoanFlow_System SHALL 월별 PMT를 `BigDecimal`을 사용하여 반올림 모드 `HALF_UP`, 소수점 이하 2자리로 다음 공식으로 계산한다: `PMT = P × r × (1 + r)^n / ((1 + r)^n - 1)` (P: 원금, r: 월 이자율, n: 상환 개월 수); IF 월 이자율(`r`)이 0이면, THEN THE LoanFlow_System SHALL PMT를 `P / n`으로 계산한다.
3. THE LoanFlow_System SHALL 각 `RepaymentSchedule`에 `installmentNumber`(1부터 시작하는 순번), `dueDate`(대출 실행일로부터 매월 같은 날짜, 해당 월에 그 날짜가 없으면 말일), `scheduledAmount`, `principalPortion`, `interestPortion`, `remainingPrincipal`, `scheduleStatus`(초기값 `PENDING`) 필드를 저장한다.
4. THE LoanFlow_System SHALL 마지막 회차의 `remainingPrincipal`이 정확히 0원이 되도록 반올림 오차를 마지막 회차의 `principalPortion`에 가감 조정한다.
5. WHEN `GET /api/loan-executions/{executionId}/repayment-schedules` 요청이 수신되면, THE LoanFlow_System SHALL 전체 상환 스케줄을 `installmentNumber` 기준 오름차순으로 반환한다; IF `executionId`에 해당하는 `LoanExecution`이 존재하지 않으면, THEN THE LoanFlow_System SHALL 해당 리소스를 찾을 수 없음을 나타내는 오류 응답을 반환한다.
6. THE LoanFlow_System SHALL 상환 스케줄 생성을 대출 실행과 동일한 트랜잭션 내에서 수행하여, 스케줄 생성 중 오류 발생 시 대출 실행 저장도 함께 롤백되도록 한다.

---

### Requirement 7: 상환 처리

**User Story:** As a 금융 담당자, I want 고객의 대출 상환을 처리하는 API, so that 상환 내역을 기록하고 잔여 상환 스케줄을 갱신할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/loan-executions/{executionId}/repayments` 요청이 수신되고 대상 `RepaymentSchedule`의 `scheduleStatus`가 `PENDING` 또는 `OVERDUE`이면, THE LoanFlow_System SHALL `RepaymentRecord`를 생성하고 대상 스케줄의 `scheduleStatus`를 `PAID`로 변경하며 HTTP 200을 반환한다.
2. THE LoanFlow_System SHALL `RepaymentRecord`에 `repaidAmount`, `repaidAt`, `repaymentMethod` 필드를 기록하며, `repaidAt`은 요청 수신 시각(서버 기준)으로 설정하고, `repaymentMethod`는 요청 본문에 포함된 값으로 설정한다.
3. IF 상환 요청에서 `repaidAmount`가 0 이하이거나 소수점 셋째 자리 이상이면, THEN THE LoanFlow_System SHALL HTTP 400과 유효하지 않은 금액임을 나타내는 오류 메시지를 반환한다.
4. IF 상환 요청에서 `repaidAmount`가 해당 `RepaymentSchedule`의 `scheduledAmount`와 일치하지 않으면, THEN THE LoanFlow_System SHALL HTTP 400과 금액 불일치를 나타내는 오류 메시지를 반환하며 `RepaymentRecord`를 생성하지 않는다.
5. IF 상환 요청 본문에 `repaidAmount` 또는 `repaymentMethod` 필드가 누락되면, THEN THE LoanFlow_System SHALL HTTP 400과 누락된 필드를 나타내는 오류 메시지를 반환한다.
6. IF 대상 `RepaymentSchedule`의 `scheduleStatus`가 이미 `PAID`이면, THEN THE LoanFlow_System SHALL HTTP 409를 반환하고 `RepaymentRecord`를 생성하지 않는다.
7. IF `executionId`에 해당하는 대출 실행 건이 존재하지 않으면, THEN THE LoanFlow_System SHALL HTTP 404와 해당 리소스를 찾을 수 없음을 나타내는 오류 메시지를 반환한다.
8. WHEN `GET /api/loan-executions/{executionId}/repayments` 요청이 수신되면, THE LoanFlow_System SHALL 해당 대출의 전체 `RepaymentRecord` 목록을 `repaidAt` 오름차순으로 정렬하여 반환한다.
9. THE LoanFlow_System SHALL 상환 처리를 단일 트랜잭션으로 수행하여 `RepaymentRecord` 생성과 `RepaymentSchedule` 상태 변경의 원자성을 보장하며, 트랜잭션 실패 시 두 변경 사항 모두 롤백하고 HTTP 500을 반환한다.

---

### Requirement 8: 연체 관리

**User Story:** As a 금융 담당자, I want 납부 기일이 지난 미납 스케줄을 연체 상태로 관리하는 기능, so that 연체 현황을 파악하고 적절한 사후 조치를 취할 수 있다.

#### Acceptance Criteria

1. WHEN `POST /api/admin/overdue-check` 요청이 수신되면, THE LoanFlow_System SHALL `dueDate`가 현재 날짜(시각 무관, 날짜 기준) 이전이고 `scheduleStatus`가 `PENDING`인 모든 `RepaymentSchedule`의 `scheduleStatus`를 `OVERDUE`로 일괄 변경한다.
2. WHEN `POST /api/admin/overdue-check` 처리가 완료되면, THE LoanFlow_System SHALL 응답에 이번 요청으로 `OVERDUE`로 변경된 `RepaymentSchedule` 건수(0 이상의 정수)를 포함하여 반환한다.
3. IF `POST /api/admin/overdue-check` 처리 중 오류가 발생하면, THEN THE LoanFlow_System SHALL 단일 트랜잭션 롤백을 통해 이미 `OVERDUE`로 변경된 `RepaymentSchedule`을 포함하여 어떠한 `scheduleStatus`도 변경되지 않은 상태로 되돌리고 오류 응답을 반환한다.
4. WHEN `GET /api/loan-executions/{executionId}/repayment-schedules` 요청이 수신되면, THE LoanFlow_System SHALL 각 `RepaymentSchedule`의 현재 `scheduleStatus`(`PENDING`, `PAID`, `OVERDUE`) 및 `dueDate`를 포함하여 반환한다.
5. IF `GET /api/loan-executions/{executionId}/repayment-schedules` 요청에서 `executionId`에 해당하는 대출 실행 건이 존재하지 않으면, THEN THE LoanFlow_System SHALL 해당 리소스를 찾을 수 없음을 나타내는 오류 응답을 반환한다.
6. WHILE `RepaymentSchedule`의 `scheduleStatus`가 `OVERDUE`인 동안, THE LoanFlow_System SHALL 해당 스케줄에 대한 상환 처리 요청을 수용하고 `scheduleStatus`를 `PAID`로 변경한다.

---

### Requirement 9: 보안 및 API 접근 제어

**User Story:** As a 시스템 운영자, I want API 엔드포인트에 인증·인가 체계가 적용되는 기능, so that 권한 없는 접근으로부터 금융 데이터를 보호할 수 있다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL Spring Security를 사용하여 모든 `/api/**` 엔드포인트에 인증을 요구한다.
2. THE LoanFlow_System SHALL HTTP Basic 인증 또는 JWT Bearer 토큰 방식을 지원한다.
3. WHEN 인증되지 않은 요청이 수신되면, THE LoanFlow_System SHALL HTTP 401을 반환한다.
4. WHERE Swagger/OpenAPI UI가 활성화된 경우, THE LoanFlow_System SHALL `/swagger-ui/**` 및 `/v3/api-docs/**` 경로를 인증 없이 접근 가능하도록 허용한다.

---

### Requirement 10: 예외 처리 및 API 표준

**User Story:** As a API 사용자, I want 모든 오류 응답이 일관된 형식으로 제공되는 기능, so that 클라이언트에서 오류를 예측 가능한 방식으로 처리할 수 있다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL 모든 오류 응답을 `timestamp`, `status`, `error`, `message`, `path` 필드를 포함하는 통일된 JSON 구조로 반환한다.
2. WHEN Bean Validation 실패가 발생하면, THE LoanFlow_System SHALL HTTP 400과 함께 필드별 오류 메시지를 반환한다.
3. THE LoanFlow_System SHALL `@ControllerAdvice`를 사용하여 전역 예외 처리기를 구현하며, 해당 처리기는 `ResourceNotFoundException`, `DuplicateResourceException`, `InvalidStateException`, `MethodArgumentNotValidException` 등 주요 예외를 실제로 처리하여 일관된 오류 응답을 반환하여야 한다.
4. THE LoanFlow_System SHALL Swagger/OpenAPI 3.0 문서를 `/v3/api-docs` 경로에 자동으로 생성하며, 주요 엔드포인트에 `@Operation` 및 `@ApiResponse` 어노테이션을 적용한다.
5. THE LoanFlow_System SHALL 금융 금액 계산에 `BigDecimal`을 사용하며, 이자 계산 시 반올림 모드를 `HALF_UP`으로 적용한다.

---

### Requirement 11: 계층 분리 및 데이터 정합성

**User Story:** As a 개발자, I want Controller-Service-Repository 계층이 명확히 분리되고 트랜잭션이 적절히 관리되는 구조, so that 코드 유지보수성과 금융 거래의 데이터 정합성을 확보할 수 있다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL Controller, Service, Repository 계층을 분리하고, 비즈니스 로직은 Service 계층에 위치시킨다.
2. THE LoanFlow_System SHALL 모든 `Entity`를 외부에 직접 노출하지 않고 Request/Response DTO를 통해 데이터를 송수신한다.
3. THE LoanFlow_System SHALL 상태 변경을 수반하는 Service 메서드에 `@Transactional`을 적용하여 원자성을 보장한다.
4. THE LoanFlow_System SHALL 모든 `Entity`에 `createdAt`, `updatedAt` 필드를 포함하여 감사 추적성(audit trail)을 제공한다.
5. THE LoanFlow_System SHALL 주요 비즈니스 로직(자동 심사 엔진, PMT 계산, 상태 전이)에 대해 JUnit5와 Mockito를 사용한 단위 테스트를 작성한다.
6. THE LoanFlow_System SHALL H2 인메모리 데이터베이스를 사용한 통합 테스트를 작성하여 주요 API 엔드포인트의 동작을 검증한다.

---

### Requirement 12: 애플리케이션 컨테이너화

**User Story:** As a 개발자, I want Spring Boot 애플리케이션을 Docker 이미지로 패키징하는 기능, so that 환경에 관계없이 일관된 방식으로 배포할 수 있다.

#### Acceptance Criteria

1. WHEN `docker build` 명령이 실행되면, THE LoanFlow_System SHALL `Dockerfile`을 사용하여 Spring Boot 애플리케이션을 포함한 Docker 이미지를 성공적으로 빌드한다.
2. THE LoanFlow_System SHALL `Dockerfile`에서 멀티 스테이지 빌드를 사용하여 빌드 환경과 런타임 환경을 분리하고, 최종 이미지에는 JRE와 빌드된 JAR 파일만 포함한다.
3. THE LoanFlow_System SHALL DB 접속 정보(`spring.datasource.url`, `spring.datasource.username`, `spring.datasource.password`), Spring Security 자격증명 등 민감한 설정값을 Docker 이미지 내부에 하드코딩하지 않는다.
4. THE LoanFlow_System SHALL 환경별 설정을 `application.properties`(공통), `application-local.properties`(로컬), `application-prod.properties`(운영)으로 분리하며, 활성 프로파일은 `SPRING_PROFILES_ACTIVE` 환경변수로 주입한다.
5. WHEN Docker 컨테이너가 실행되면, THE LoanFlow_System SHALL 컨테이너 외부에서 주입된 환경변수(`DB_URL`, `DB_USERNAME`, `DB_PASSWORD` 등)를 사용하여 정상적으로 기동한다; IF 필수 환경변수 중 하나라도 누락된 경우, THEN THE LoanFlow_System SHALL 기본값으로 대체하지 않고 즉시 기동을 실패시켜야 한다(fail-fast).
6. THE LoanFlow_System SHALL `/actuator/health` 엔드포인트를 Docker `HEALTHCHECK` 또는 ECS 헬스체크에서 사용할 수 있도록 노출한다.

---

### Requirement 13: AWS 컨테이너 배포

**User Story:** As a 운영자, I want Spring Boot 컨테이너를 AWS ECS Fargate에 배포하는 인프라, so that 서버 관리 없이 컨테이너를 안정적으로 운영할 수 있다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL Docker 이미지를 Amazon ECR 프라이빗 리포지토리에 저장하며, 이미지 태그는 Git 커밋 SHA 또는 `latest`를 사용한다.
2. THE LoanFlow_System SHALL Amazon ECS Fargate를 사용하여 Spring Boot 컨테이너를 실행하며, Task Definition에 CPU·메모리 할당, 컨테이너 포트(8080), 환경변수 주입, CloudWatch 로그 그룹을 명시한다.
3. THE LoanFlow_System SHALL Application Load Balancer(ALB)를 ECS 서비스 앞에 위치시켜 포트 80(HTTP) 또는 443(HTTPS)으로 수신한 요청을 ECS 태스크의 포트 8080으로 전달한다.
4. THE LoanFlow_System SHALL VPC 내에 Public Subnet(ALB, NAT Gateway 배치)과 Private Subnet(ECS 태스크, RDS 배치)을 분리하여 구성한다.
5. THE LoanFlow_System SHALL ECS 태스크는 Private Subnet에 배치하고, ALB에서 ECS 태스크로의 트래픽만 허용하는 보안 그룹 규칙을 적용한다.
6. WHEN ALB 헬스체크 경로(`/actuator/health`)가 HTTP 200을 반환하면, THE LoanFlow_System SHALL ECS 태스크를 정상(healthy) 상태로 등록한다.
7. IF ECS 태스크가 비정상 종료되면, THEN THE LoanFlow_System SHALL ECS 서비스가 자동으로 태스크를 재시작한다.

---

### Requirement 14: 데이터베이스 운영

**User Story:** As a 운영자, I want Amazon RDS for MySQL을 안전하게 운영하는 환경, so that 데이터베이스 접속 정보가 노출되지 않고 애플리케이션과 DB 간 접근이 제어된다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL Amazon RDS for MySQL 8.0 인스턴스를 Private Subnet에 배치하여 인터넷에서 직접 접근할 수 없도록 한다.
2. THE LoanFlow_System SHALL RDS 인스턴스에 대한 인바운드 접근을 ECS 태스크의 보안 그룹에서 오는 MySQL 포트(3306) 트래픽만 허용하는 보안 그룹을 적용한다.
3. THE LoanFlow_System SHALL DB 접속 정보(`host`, `port`, `dbname`, `username`, `password`)를 AWS Secrets Manager에 저장하며, ECS 태스크 실행 시 Secrets Manager에서 환경변수로 주입한다.
4. THE LoanFlow_System SHALL ECS 태스크 실행 역할(Task Execution Role)에 해당 Secrets Manager 시크릿에 대한 `secretsmanager:GetSecretValue` 권한만 최소 권한으로 부여한다.
5. IF RDS 인스턴스에 대한 직접 연결 시도가 Private Subnet 외부에서 발생하면, THEN 보안 그룹 규칙에 의해 연결이 차단된다.

---

### Requirement 15: CI/CD 자동화

**User Story:** As a 개발자, I want GitHub Actions 기반 CI/CD 파이프라인, so that 코드 변경 시 자동으로 테스트·빌드·배포가 수행된다.

#### Acceptance Criteria

1. WHEN GitHub에 Pull Request가 생성되거나 업데이트되면, THE LoanFlow_System SHALL GitHub Actions 워크플로우가 자동으로 실행되어 `./gradlew test`를 수행하고 테스트 결과를 PR 체크에 반영한다.
2. WHEN `main` 브랜치에 Push 또는 Merge가 발생하면, THE LoanFlow_System SHALL GitHub Actions 워크플로우가 자동으로 Docker 이미지를 빌드하고 ECR에 Push한다.
3. THE LoanFlow_System SHALL GitHub Actions에서 AWS 인증 시 IAM OIDC Provider를 사용하여 Access Key를 GitHub Secrets에 저장하지 않고 임시 자격증명을 발급받는다.
4. WHEN ECR Push가 완료되면, THE LoanFlow_System SHALL GitHub Actions 워크플로우가 ECS 서비스를 업데이트하여 새 이미지로 롤링 배포를 수행한다.
5. WHEN ECS 배포가 시작되면, THE LoanFlow_System SHALL GitHub Actions 워크플로우가 ECS 서비스의 배포 완료 여부(`aws ecs wait services-stable`)를 확인하고 타임아웃(10분) 내에 완료되지 않으면 워크플로우를 실패로 처리한다.
6. THE LoanFlow_System SHALL CI 워크플로우(`pr-check.yml`)와 CD 워크플로우(`deploy.yml`)를 별도 파일로 분리하여 관리한다.
7. THE LoanFlow_System SHALL AWS Access Key, DB 비밀번호 등 민감한 값을 GitHub 코드나 워크플로우 파일에 평문으로 포함하지 않으며, 필요한 경우 GitHub Environment Secrets를 사용한다.

---

### Requirement 16: 모니터링 및 운영

**User Story:** As a 운영자, I want CloudWatch를 통해 애플리케이션 로그와 ECS 서비스 상태를 확인하는 환경, so that 장애 발생 시 원인을 신속하게 추적할 수 있다.

#### Acceptance Criteria

1. WHERE `awslogs` 드라이버와 CloudWatch Logs 로그 그룹(`/ecs/loanflow`)이 ECS Task Definition에 올바르게 설정된 경우, THE LoanFlow_System SHALL 컨테이너의 표준 출력(stdout/stderr) 로그를 해당 로그 그룹에 자동으로 수집한다.
2. THE LoanFlow_System SHALL Spring Boot 애플리케이션 로그에 요청 ID 또는 트랜잭션 ID를 포함하여 단일 요청의 전체 처리 흐름을 CloudWatch Logs에서 추적할 수 있도록 한다.
3. WHEN ECS 서비스 배포 후 헬스체크 엔드포인트(`/actuator/health`)가 HTTP 200을 반환하면, THE LoanFlow_System SHALL 배포가 성공적으로 완료된 것으로 확인한다.
4. THE LoanFlow_System SHALL CloudWatch Logs에서 애플리케이션 오류(ERROR 레벨 로그)와 예외 스택 트레이스를 조회할 수 있도록 로그 포맷을 구성한다.
5. WHEN 애플리케이션 오류가 발생하면, THE LoanFlow_System SHALL 오류 메시지, 발생 시각, 요청 경로, HTTP 상태 코드를 로그에 기록하여 원인 추적을 지원한다.

---

### Requirement 17: 인프라 보안

**User Story:** As a 보안 담당자, I want AWS 리소스에 최소 권한 원칙이 적용되고 민감한 정보가 안전하게 관리되는 환경, so that 보안 사고 발생 가능성을 최소화할 수 있다.

#### Acceptance Criteria

1. THE LoanFlow_System SHALL GitHub Actions에서 사용하는 IAM Role에 ECR Push(`ecr:GetAuthorizationToken`, `ecr:BatchCheckLayerAvailability`, `ecr:PutImage` 등)와 ECS 배포(`ecs:UpdateService`, `ecs:DescribeServices` 등)에 필요한 권한만 최소 권한으로 부여한다.
2. THE LoanFlow_System SHALL RDS MySQL 포트(3306)를 인터넷 게이트웨이나 Public Subnet에서 접근할 수 없도록 보안 그룹 및 네트워크 ACL을 설정한다.
3. THE LoanFlow_System SHALL AWS Access Key ID와 Secret Access Key를 GitHub 저장소 코드, 워크플로우 파일, Docker 이미지 레이어에 평문으로 저장하지 않는다.
4. THE LoanFlow_System SHALL 운영 환경의 DB 비밀번호, Spring Security 자격증명, JWT 시크릿 등 모든 인증 정보를 AWS Secrets Manager 또는 GitHub Environment Secrets를 통해 관리하며 소스 코드에 하드코딩하지 않는다.
5. THE LoanFlow_System SHALL ECS 태스크 역할(Task Role)과 태스크 실행 역할(Task Execution Role)을 분리하여 각각 필요한 최소 권한만 부여한다.
6. IF GitHub Actions 워크플로우에서 OIDC 인증에 실패하면, THEN AWS 리소스에 대한 모든 접근이 거부되며 배포가 중단되고, 이미 부분적으로 적용된 배포 변경사항은 자동으로 롤백되어 이전 안정 상태로 복원된다.
