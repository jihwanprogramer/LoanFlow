# LoanFlow

Spring Boot 대출 신청 REST API. 고객 등록 → 대출 신청 → 심사 시작/결과/취소까지 HTTP로 처리합니다.

현재 체크아웃의 컨트롤러·서비스·설정 기준입니다. `.kiro`에만 있고 코드에 없는 자동심사 엔진·대출 실행·상환은 포함하지 않습니다. 설계 메모는 [docs/TECHNICAL_DECISIONS.md](docs/TECHNICAL_DECISIONS.md)를 보세요.

## Features

### Customer
- 등록, 단건·목록 조회
- 주민번호 (`residentRegistrationNumber`): `RrnCryptoService`로 HMAC-SHA256 중복 검사 + AES-256-GCM 암호문 저장(`residentRegistrationNumberEncrypted` / `residentRegistrationNumberHmac`), 조회 시 decrypt 후 마스킹 (`앞6자리-*******`)
- 동일 주민번호 재등록 → 409 (`DuplicateResourceException`; UNIQUE hmac + integrity 위반 매핑)

### Loan application
- 등록·단건 조회·고객별 목록 (고객당 다건 신청 허용)
- 취소: `SUBMITTED` → `CANCELLED`

### Review / status
- 심사 시작: `SUBMITTED` 또는 `SUPPLEMENT_REQUESTED` → `UNDER_REVIEW`
- 심사 결과: `UNDER_REVIEW` → `APPROVED` | `REJECTED` | `SUPPLEMENT_REQUESTED`
- 상태 변경(`cancel` / `startReview` / `submitReviewResult`)은 행 단위 `PESSIMISTIC_WRITE` 후 엔티티 전이 규칙 적용

### Cross-cutting
- HTTP Basic (`admin` + `SECURITY_PASSWORD`)
- Bean Validation, 공통 `ErrorResponse`
- OpenAPI / Swagger UI
- Docker Compose (MySQL + app)

## Tech stack

| Layer | Choice |
|-------|--------|
| Language | Java 17 (Gradle toolchain) |
| Framework | Spring Boot **4.1.2** — Web MVC, Data JPA, Security, Validation |
| API docs | springdoc OpenAPI **3.0.0** |
| Runtime DB | MySQL **8.0.41** (Compose image), `mysql-connector-j` |
| Test DB | H2 in-memory (`jdbc:h2:mem:testdb`, profile `test`) only |
| Build | Gradle Wrapper |

## Architecture

요청은 Controller → Service → Repository → DB입니다. 고객 등록/조회는 `CustomerService`가 `RrnCryptoService`(HMAC-SHA256 / AES-256-GCM)를 호출한 뒤 저장·마스킹합니다. 대출 `cancel` / `startReview` / `submitReviewResult`만 `findByIdForUpdate` 후 엔티티 상태 메서드를 적용합니다.

```mermaid
flowchart TD
  Client["Client (HTTP Basic)"] --> Ctrl["Controller"]
  Ctrl --> CustSvc["CustomerService"]
  Ctrl --> LoanSvc["LoanApplicationService"]
  CustSvc -->|"register/get: hmac·encrypt·decrypt"| Crypto["RrnCryptoService\nHMAC-SHA256 + AES-256-GCM"]
  CustSvc --> CustRepo["CustomerRepository"]
  LoanSvc -->|"cancel / startReview / submitReviewResult"| Lock["findByIdForUpdate\nPESSIMISTIC_WRITE"]
  Lock --> Entity["LoanApplication\nstatus methods"]
  LoanSvc -->|"get/register: findById / save"| LoanRepo["LoanApplicationRepository"]
  Entity -->|"mutate then save"| LoanRepo
  CustRepo --> DB["MySQL or H2 tests"]
  LoanRepo --> DB
```

## Loan status flow

```mermaid
stateDiagram-v2
  [*] --> SUBMITTED: POST /loan-applications
  SUBMITTED --> CANCELLED: DELETE cancel
  SUBMITTED --> UNDER_REVIEW: POST .../review
  SUPPLEMENT_REQUESTED --> UNDER_REVIEW: POST .../review
  UNDER_REVIEW --> APPROVED: POST .../result APPROVED
  UNDER_REVIEW --> REJECTED: POST .../result REJECTED
  UNDER_REVIEW --> SUPPLEMENT_REQUESTED: POST .../result SUPPLEMENT_REQUESTED
```

주민번호 중복 고객만 UNIQUE로 막습니다. 고객당 대출 신청 건수 제한은 없습니다.

## Run

### 1. Prep
- JDK 17+
- MySQL: Compose 사용 시 호스트 `3307` → 컨테이너 `3306`
- Compose용으로 `.env.example` → `.env` 복사 (값은 placeholder만; 시크릿 커밋 금지)
- Spring `bootRun`은 `.env`를 읽지 **않습니다**. Compose만 자동 로드합니다.

### 2. Env vars

| Name | Role |
|------|------|
| `DB_PASSWORD` | MySQL password (`spring.datasource.password`) |
| `DB_HOST` / `DB_PORT` / `DB_USERNAME` | Optional (defaults `localhost` / `3307` / `root`) |
| `RRN_ENCRYPTION_KEY` | Base64 **32-byte** AES key. Optional on `local` (기동은 가능, 고객 RRN API는 fail-closed). Required on `prod`. |
| `RRN_HMAC_SECRET` | HMAC secret. Same local/prod rules as encryption key. |
| `SECURITY_PASSWORD` | HTTP Basic password for user `admin` (코드에 로컬용 기본값 있음; 실사용 시 오버라이드) |
| `SPRING_PROFILES_ACTIVE` | Profile override (`spring.profiles.default=local`) |

### 3. bootRun (host → MySQL on `3307`)

```powershell
$env:DB_PASSWORD="..."
$env:RRN_ENCRYPTION_KEY="..."   # customer APIs에 필요
$env:RRN_HMAC_SECRET="..."
.\gradlew.bat bootRun
```

- Default profile: `local`
- RRN 키 없이 기동 가능; 고객 등록/조회는 crypto 호출 시 실패 (의도된 동작)
- App port: **8080** (변경하지 않은 경우)

### 4. Docker Compose

```powershell
docker compose up --build
```

| Service | Host access | Notes |
|---------|-------------|--------|
| app | `http://localhost:8081` → container `8080` | `SPRING_PROFILES_ACTIVE=prod`; RRN 키 없으면 기동 실패 |
| mysql | `localhost:3307` | Named volume `loanflow-mysql-data` — `down -v`는 데이터 삭제 |

### Swagger / auth
- UI: `http://localhost:8080/swagger-ui/index.html` (Compose면 `:8081`)
- OpenAPI JSON: `/v3/api-docs` (permitAll)
- `/api/**`: HTTP Basic, username `admin`

## API

`/api/**`는 인증 필요 (Swagger/OpenAPI 제외).

### Customers — base `/api/customers`

| Method | Path | Success | Description |
|--------|------|---------|-------------|
| POST | `/api/customers` | 201 | 등록. Body: `name`, `residentRegistrationNumber` (`\d{13}`), `annualIncome`, `phoneNumber`, `email` |
| GET | `/api/customers/{customerId}` | 200 | 단건. 응답 필드 `residentRegistrationNumber`는 마스킹 값 |
| GET | `/api/customers?page=&size=` | 200 | 목록 페이지. `size` 최대 100 |

### Loan applications — base `/api`

| Method | Path | Success | Description |
|--------|------|---------|-------------|
| POST | `/api/loan-applications` | 201 | 신청 등록 → `SUBMITTED`. Body: `customerId`, `requestedAmount`, `loanTermMonths`, `purpose` |
| GET | `/api/loan-applications/{applicationId}` | 200 | 단건 조회 |
| GET | `/api/customers/{customerId}/loan-applications` | 200 | 고객별 목록 (없으면 `[]`) |
| DELETE | `/api/loan-applications/{applicationId}` | 200 | 취소 (`SUBMITTED`만) |
| POST | `/api/loan-applications/{applicationId}/review` | 200 | 심사 시작 → `UNDER_REVIEW` |
| POST | `/api/loan-applications/{applicationId}/result` | 200 | 결과. Body: `{"result":"APPROVED"\|"REJECTED"\|"SUPPLEMENT_REQUESTED"}` (`LoanReviewResultRequest.result`) |

### Errors (`ErrorResponse` JSON)

| HTTP | When |
|------|------|
| 400 | Validation / malformed JSON (잘못된 `ReviewResult` 포함) |
| 401 | Basic auth 누락·실패 |
| 404 | 없는 customer / application |
| 409 | 중복 RRN; 잘못된 상태 전이 (`InvalidStateException`); 동시성에서 락 후 상태 검사 실패 |
| 500 | 미처리 예외 (`local`에서 RRN 키 없이 고객 crypto 호출 포함) |

## Tests

Profile **`test`** → H2 in-memory (`application-test.properties`). Compose/prod MySQL 볼륨은 사용하지 않습니다.

```powershell
.\gradlew.bat test
```

| Kind | Classes (examples) | Purpose |
|------|--------------------|---------|
| Unit / service | `LoanApplicationServiceTest`, `RrnCryptoServiceTest` | 전이·crypto 규칙 |
| Controller MockMvc | `CustomerControllerTest`, `LoanApplicationControllerTest` | HTTP 상태·JSON·예외 매핑 (service mock) |
| Security | `SecurityConfigTest` | 401 / permitAll 문서 경로 |
| API IT | `CustomerApiIntegrationTest`, `LoanApplicationApiIntegrationTest` | Controller→Service→Repository→H2 |
| Concurrency | `LoanApplicationConcurrencyTest`, `CustomerConcurrencyTest` | ExecutorService+CountDownLatch: approve vs reject, cancel vs startReview, duplicate cancel; 고객 동시/순차 중복 RRN |
| Context / audit | `LoanFlowApplicationTests`, `BaseEntityAuditingTest` | 컨텍스트·감사 필드 |

이 README 수정 패스에서는 테스트 스위트를 **다시 실행하지 않았습니다.** 위 명령으로 로컬에서 확인하세요.

## Project structure

```
src/main/java/com/loanflow/
  customer/     controller, service, entity, dto, repository
  loan/         controller, service, entity, dto, repository, enums
  common/       security, crypto, exception, BaseEntity
src/main/resources/   application*.properties
src/test/             H2-backed tests
docker-compose.yml, Dockerfile, .env.example
docs/TECHNICAL_DECISIONS.md
```
