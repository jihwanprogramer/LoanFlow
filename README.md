# LoanFlow

Spring Boot 기반 대출 신청 API입니다. 고객을 등록하고, 대출 신청을 올린 뒤, 심사 시작·결과(승인/거절/보완요청)·취소를 HTTP로 다룹니다.

이 README는 현재 체크아웃의 컨트롤러·서비스·설정 파일을 기준으로 작성했습니다. `.kiro` 스펙에만 있고 코드에 없는 자동심사 엔진·실행·상환 등은 넣지 않았습니다.

## Features (implemented)

- 고객 등록 / 단건·목록 조회 (주민번호는 HMAC 중복검사 + AES-GCM 암호문 저장, 응답은 마스킹)
- 대출 신청 등록·조회·고객별 목록
- 신청 취소 (`SUBMITTED` → `CANCELLED`)
- 심사 시작 (`SUBMITTED` 또는 `SUPPLEMENT_REQUESTED` → `UNDER_REVIEW`)
- 심사 결과 (`UNDER_REVIEW` → `APPROVED` | `REJECTED` | `SUPPLEMENT_REQUESTED`)
- HTTP Basic 인증, Bean Validation, `ErrorResponse` 공통 예외 처리
- OpenAPI / Swagger UI (`/v3/api-docs`, `/swagger-ui`)
- Docker Compose로 MySQL + 앱 기동 (호스트 MySQL `3307`, 앱 `8081`)

## Stack

| Piece | Version / note |
|--------|----------------|
| Java | 17 (Gradle toolchain) |
| Spring Boot | 4.1.2 (Web MVC, Data JPA, Security, Validation) |
| springdoc OpenAPI | 3.0.0 |
| MySQL | 8.0.41 (Compose image); connector via `mysql-connector-j` |
| H2 | test runtime only (`jdbc:h2:mem:testdb`, profile `test`) |
| Build | Gradle Wrapper |

## Architecture / API flow

```
Client (HTTP Basic)
  → Controller (Customer / LoanApplication)
  → Service (@Transactional)
  → Repository (JPA)
  → MySQL (local/Compose) or H2 (tests)

RRN path: CustomerService → RrnCryptoService (HMAC + AES-GCM)
State path: LoanApplication entity methods enforce transitions;
  cancel / startReview / submitReviewResult load the row with PESSIMISTIC_WRITE.
```

**Status machine (as coded):**

```
SUBMITTED ──cancel──► CANCELLED
SUBMITTED ──startReview──► UNDER_REVIEW
SUPPLEMENT_REQUESTED ──startReview──► UNDER_REVIEW
UNDER_REVIEW ──result──► APPROVED | REJECTED | SUPPLEMENT_REQUESTED
```

한 고객이 여러 건의 대출 신청을 갖는 것은 허용됩니다. 주민번호 중복 고객만 UNIQUE로 막습니다.

## Run locally

### Prerequisites

- JDK 17+
- MySQL reachable on the URL you configure (Compose maps host `3307` → container `3306`)
- Env vars (see below). Spring Boot **does not** load `.env` for `bootRun`; Compose does.

### Env vars

| Name | Role |
|------|------|
| `DB_PASSWORD` | MySQL password (`spring.datasource.password`) |
| `DB_HOST` / `DB_PORT` / `DB_USERNAME` | Optional overrides (defaults `localhost` / `3307` / `root`) |
| `RRN_ENCRYPTION_KEY` | Base64 **32-byte** AES key. Optional on `local` (app starts without it; customer RRN APIs fail closed). Required on `prod`. |
| `RRN_HMAC_SECRET` | HMAC secret. Same local/prod rules as encryption key. |
| `SECURITY_PASSWORD` | HTTP Basic password for user `admin` (code default exists for local convenience; override in real use) |
| `SPRING_PROFILES_ACTIVE` | Override profile (`local` is default via `spring.profiles.default`) |

Placeholders only: copy `.env.example` → `.env` for Compose. Do not commit real secrets.

### bootRun (host → Compose MySQL on 3307)

```powershell
# PowerShell example — set real values yourself
$env:DB_PASSWORD="..."
$env:RRN_ENCRYPTION_KEY="..."   # needed for customer APIs
$env:RRN_HMAC_SECRET="..."
.\gradlew.bat bootRun
```

Default profile is `local`. Without RRN keys the process can still start; calling customer register/get hits crypto and fails (by design).

App listens on **8080** unless you change it.

### Docker Compose

```powershell
# .env with DB_PASSWORD, RRN_ENCRYPTION_KEY, RRN_HMAC_SECRET
docker compose up --build
```

- App: `http://localhost:8081` (maps to container 8080), profile **`prod`** (missing RRN keys → startup fails)
- MySQL: host `localhost:3307`
- Do not use `docker compose down -v` unless you intentionally wipe the named volume

### Swagger

- UI: `http://localhost:8080/swagger-ui/index.html` (or `:8081` under Compose)
- Docs: `/v3/api-docs` (permitAll)

Auth for `/api/**`: HTTP Basic, username `admin`.

## API list

All `/api/**` require authentication unless noted.

### Customers — `/api/customers`

| Method | Path | Success | Notes |
|--------|------|---------|--------|
| POST | `/api/customers` | 201 | Body: name, RRN (`\d{13}`), annualIncome, phone, email |
| GET | `/api/customers/{customerId}` | 200 | Masked RRN in response |
| GET | `/api/customers?page=&size=` | 200 | Page; size capped at 100 in controller |

### Loan applications — `/api`

| Method | Path | Success | Notes |
|--------|------|---------|--------|
| POST | `/api/loan-applications` | 201 | Creates `SUBMITTED` |
| GET | `/api/loan-applications/{applicationId}` | 200 | |
| GET | `/api/customers/{customerId}/loan-applications` | 200 | Empty list if none |
| DELETE | `/api/loan-applications/{applicationId}` | 200 | Cancel; `SUBMITTED` only |
| POST | `/api/loan-applications/{applicationId}/review` | 200 | → `UNDER_REVIEW` |
| POST | `/api/loan-applications/{applicationId}/result` | 200 | Body: `{"result":"APPROVED"\|"REJECTED"\|"SUPPLEMENT_REQUESTED"}` |

### Main error responses (`ErrorResponse` JSON)

| HTTP | When |
|------|------|
| 400 | Validation failure / malformed JSON (incl. invalid `ReviewResult` enum) |
| 401 | Missing/wrong Basic auth |
| 404 | Unknown customer or application |
| 409 | Duplicate RRN; illegal status transition (`InvalidStateException`); concurrent loser after lock also surfaces as 409 via state check |
| 500 | Unhandled errors (including missing RRN keys when customer crypto is invoked on `local`) |

## Tests

Profile **`test`** → `src/test/resources/application-test.properties` → **H2 in-memory**, not the Compose MySQL volume.

```powershell
.\gradlew.bat test
```

What exists in `src/test` (by kind):

- **Unit / service:** `LoanApplicationServiceTest`, `RrnCryptoServiceTest`
- **Controller (MockMvc + mocked services):** `CustomerControllerTest`, `LoanApplicationControllerTest`
- **Security smoke:** `SecurityConfigTest`
- **API IT (Controller → Service → Repository → H2):** `CustomerApiIntegrationTest`, `LoanApplicationApiIntegrationTest`
- **Concurrency (threads + latches on H2):** `LoanApplicationConcurrencyTest`, `CustomerConcurrencyTest`
- Context / auditing: `LoanFlowApplicationTests`, `BaseEntityAuditingTest`

This docs pass did **not** re-run the suite; run the command above to verify on your machine.

## Project layout (main)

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
