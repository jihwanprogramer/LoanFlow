# LoanFlow

## 소개

Spring Boot 기반 대출 신청 REST API입니다. 고객 등록 → 대출 신청 → 심사 시작·결과·취소까지 HTTP로 처리합니다.

현재 체크아웃의 Controller·Service·설정 파일을 기준으로 작성했습니다. `.kiro` 스펙에만 있고 코드에 없는 자동심사 엔진·대출 실행·상환은 포함하지 않습니다. 설계 메모는 [docs/TECHNICAL_DECISIONS.md](docs/TECHNICAL_DECISIONS.md)를 참고하세요.

## 주요 기능

### 고객 (Customer)
- 등록, 단건·목록 조회
- 주민번호 (`residentRegistrationNumber`): `RrnCryptoService`로 HMAC-SHA256 중복 검사 + AES-256-GCM 암호문 저장(`residentRegistrationNumberEncrypted` / `residentRegistrationNumberHmac`), 조회 시 복호화 후 마스킹 (`앞6자리-*******`)
- 동일 주민번호 재등록 → 409 (`DuplicateResourceException`; UNIQUE hmac 및 `DataIntegrityViolationException` 매핑)

### 대출 신청 (Loan application)
- 등록·단건 조회·고객별 목록 (고객당 다건 신청 허용)
- 취소: `SUBMITTED` → `CANCELLED`

### 심사 / 상태 (Review / status)
- 심사 시작: `SUBMITTED` 또는 `SUPPLEMENT_REQUESTED` → `UNDER_REVIEW`
- 심사 결과: `UNDER_REVIEW` → `APPROVED` | `REJECTED` | `SUPPLEMENT_REQUESTED`
- 상태 변경(`cancel` / `startReview` / `submitReviewResult`)은 행 단위 `PESSIMISTIC_WRITE` 후 엔티티 전이 규칙 적용

### 공통
- HTTP Basic (`admin` + `SECURITY_PASSWORD`)
- Bean Validation, 공통 `ErrorResponse`
- OpenAPI / Swagger UI
- Docker Compose (MySQL + 앱)

## 기술 스택

| 구분 | 내용 |
|------|------|
| 언어 | Java 17 (Gradle toolchain) |
| 프레임워크 | Spring Boot **4.1.2** — Web MVC, Data JPA, Security, Validation |
| API 문서 | springdoc OpenAPI **3.0.0** |
| 런타임 DB | MySQL **8.0.41** (Compose 이미지), `mysql-connector-j` |
| 테스트 DB | H2 in-memory (`jdbc:h2:mem:testdb`, profile `test`); MySQL **8.0.41** via Testcontainers (profile `mysql-it`, tag `mysql`) |
| 빌드 | Gradle Wrapper |

## 시스템 구조

요청은 Controller → Service → Repository → DB입니다. 고객 등록/조회는 `CustomerService`가 `RrnCryptoService`(HMAC-SHA256 / AES-256-GCM)를 호출한 뒤 저장·마스킹합니다. 대출 `cancel` / `startReview` / `submitReviewResult`만 `findByIdForUpdate` 후 엔티티 상태 메서드를 적용합니다.

```mermaid
flowchart TD
  Client["클라이언트 (HTTP Basic)"] --> Ctrl["컨트롤러"]
  Ctrl --> CustSvc["CustomerService\n고객 서비스"]
  Ctrl --> LoanSvc["LoanApplicationService\n대출 서비스"]
  CustSvc -->|"등록/조회: hmac·encrypt·decrypt"| Crypto["RrnCryptoService\nHMAC-SHA256 + AES-256-GCM"]
  CustSvc --> CustRepo["CustomerRepository\n고객 Repository"]
  LoanSvc -->|"cancel / startReview / submitReviewResult"| Lock["findByIdForUpdate\nPESSIMISTIC_WRITE"]
  Lock --> Entity["LoanApplication\n상태 메서드"]
  LoanSvc -->|"조회/등록: findById / save"| LoanRepo["LoanApplicationRepository\n대출 Repository"]
  Entity -->|"변경 후 save"| LoanRepo
  CustRepo --> DB["MySQL 또는 H2 테스트"]
  LoanRepo --> DB
```


## 대출 상태 흐름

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

## 실행

### 1. 준비
- JDK 17+
- MySQL: Compose 사용 시 호스트 `3307` → 컨테이너 `3306`
- Compose용으로 `.env.example` → `.env` 복사 (값은 placeholder만; 시크릿 커밋 금지)
- Spring `bootRun`은 `.env`를 읽지 **않습니다**. Compose만 자동 로드합니다.

### 2. 환경 변수

| 이름 | 역할 |
|------|------|
| `DB_PASSWORD` | MySQL 비밀번호 (`spring.datasource.password`) |
| `DB_HOST` / `DB_PORT` / `DB_USERNAME` | 선택 (기본값 `localhost` / `3307` / `root`) |
| `RRN_ENCRYPTION_KEY` | Base64 **32-byte** AES 키. `local`에서는 생략 가능(앱 기동은 가능하나, 고객 RRN API 호출 시 실패). `prod`에서는 필수. |
| `RRN_HMAC_SECRET` | HMAC 시크릿. 암호화 키와 같은 `local` / `prod` 규칙. |
| `SECURITY_PASSWORD` | 사용자명 `admin`의 HTTP Basic 비밀번호. **필수**(미설정·공백이면 기동 실패). 테스트 프로필은 `application-test.properties`에서 설정 |
| `SPRING_PROFILES_ACTIVE` | 프로필 오버라이드 (`spring.profiles.default=local`) |

### 3. bootRun (호스트 → MySQL `3307`)

```powershell
$env:DB_PASSWORD="..."
$env:SECURITY_PASSWORD="..."    # 필수 — HTTP Basic (admin)
$env:RRN_ENCRYPTION_KEY="..."   # 고객 API에 필요
$env:RRN_HMAC_SECRET="..."
.\gradlew.bat bootRun
```

- 기본 프로필: `local`
- `SECURITY_PASSWORD` 없으면 기동 실패 (의도된 동작). Compose는 `.env`의 동명 키를 app에 전달
- RRN 키 없이 기동 가능; 고객 등록/조회는 crypto 호출 시 실패 (의도된 동작)
- 앱 포트: **8080** (변경하지 않은 경우)

### 4. Docker Compose

```powershell
docker compose up --build
```

| 서비스 | 호스트 접근 | 비고 |
|--------|-------------|------|
| app | `http://localhost:8081` → 컨테이너 `8080` | `SPRING_PROFILES_ACTIVE=prod`; RRN 키 또는 `SECURITY_PASSWORD` 없으면 기동 실패 |
| mysql | `localhost:3307` | 볼륨 이름 `loanflow-mysql-data` — `down -v`는 데이터 삭제 |

### Swagger / 인증
- UI: `http://localhost:8080/swagger-ui/index.html` (Compose면 `:8081`)
- OpenAPI JSON: `/v3/api-docs` (permitAll)
- `/api/**`: HTTP Basic, 사용자명 `admin`

## API

`/api/**`는 인증이 필요합니다 (Swagger/OpenAPI 제외).

### 고객 — base `/api/customers`

| 메서드 | 경로 | 성공 | 설명 |
|--------|------|------|------|
| POST | `/api/customers` | 201 | 등록. Body: `name`, `residentRegistrationNumber` (`\d{13}`), `annualIncome`, `phoneNumber`, `email` |
| GET | `/api/customers/{customerId}` | 200 | 단건. `residentRegistrationNumber`는 마스킹 값 |
| GET | `/api/customers?page=&size=` | 200 | 목록 페이지(`size` 최대 100). 목록 항목의 `residentRegistrationNumber`도 마스킹 |

### 대출 신청 — base `/api`

| 메서드 | 경로 | 성공 | 설명 |
|--------|------|------|------|
| POST | `/api/loan-applications` | 201 | 신청 등록 → `SUBMITTED`. Body: `customerId`, `requestedAmount`, `loanTermMonths`, `purpose` |
| GET | `/api/loan-applications/{applicationId}` | 200 | 단건 조회 |
| GET | `/api/customers/{customerId}/loan-applications` | 200 | 고객별 목록 (신청 없으면 `[]`; 고객 없으면 404) |
| DELETE | `/api/loan-applications/{applicationId}` | 200 | 취소 (`SUBMITTED`만) |
| POST | `/api/loan-applications/{applicationId}/review` | 200 | 심사 시작 → `UNDER_REVIEW` |
| POST | `/api/loan-applications/{applicationId}/result` | 200 | 결과. Body: `{"result":"APPROVED"\|"REJECTED"\|"SUPPLEMENT_REQUESTED"}` (`LoanReviewResultRequest.result`) |

### 오류 응답 (`ErrorResponse` JSON)

| HTTP | 상황 |
|------|------|
| 400 | Bean Validation 실패 / 잘못된 JSON 본문 (허용되지 않는 `ReviewResult` 포함) |
| 401 | HTTP Basic 인증 누락·실패 |
| 404 | 존재하지 않는 customer / application |
| 409 | 중복 주민번호; 잘못된 상태 전이 (`InvalidStateException`); 동시 요청에서 락 획득 후 상태 검사 실패 |
| 500 | 미처리 예외 (`local`에서 RRN 키 없이 고객 crypto 호출 시 포함) |

## 테스트

### H2 (기본)

프로필 **`test`** → H2 in-memory (`application-test.properties`). Compose/운영 MySQL 볼륨은 사용하지 않습니다.

```powershell
# 전체 (Docker 있으면 MySQL IT도 포함)
.\gradlew.bat test

# H2만 (MySQL Testcontainers IT 제외)
.\gradlew.bat test -PexcludeTags=mysql
```

| 종류 | 클래스 (예시) | 목적 |
|------|---------------|------|
| 단위 / 서비스 | `LoanApplicationServiceTest`, `RrnCryptoServiceTest` | 상태 전이·crypto 규칙 |
| Controller MockMvc | `CustomerControllerTest`, `LoanApplicationControllerTest` | HTTP 상태·JSON·예외 매핑 (Service mock) |
| Security | `SecurityConfigTest` | 401 / permitAll 문서 경로 |
| API 통합 | `CustomerApiIntegrationTest`, `LoanApplicationApiIntegrationTest` | Controller→Service→Repository→H2 |
| 동시성 (H2) | `LoanApplicationConcurrencyTest`, `CustomerConcurrencyTest` | `ExecutorService` + `CountDownLatch`로 APPROVED vs REJECTED, cancel vs startReview, cancel 중복; 고객 주민번호 동시·순차 중복 |
| 컨텍스트 / 감사 | `LoanFlowApplicationTests`, `BaseEntityAuditingTest` | 애플리케이션 컨텍스트·감사 필드 |

### MySQL 8.0.41 Testcontainers (동시성 검증)

프로필 **`mysql-it`**, JUnit tag **`mysql`**. 이미지 `mysql:8.0.41`, 격리 수준 **REPEATABLE-READ** (IT에서 측정). Docker Desktop 필요. **AWS/운영 DB는 사용하지 않습니다.**

| 종류 | 클래스 | 목적 |
|------|--------|------|
| 환경 프로브 | `MysqlEnvironmentIT` | `VERSION()`, `@@transaction_isolation`, lock wait |
| 동시성 | `LoanApplicationMysqlConcurrencyIT`, `CustomerMysqlConcurrencyIT` | H2와 동일 시나리오를 실 MySQL에서 재현 |
| 상태·409 | `LoanApplicationMysqlStatePolicyIT`, `CustomerMysqlDuplicatePolicyIT` | 불법 전이 / 중복 RRN → HTTP 409 |

```powershell
# MySQL IT만
.\gradlew.bat test -PincludeTags=mysql

# 강제 재실행 (Gradle UP-TO-DATE 캐시 회피 — 반복 측정 시 권장)
.\gradlew.bat test --rerun-tasks -PincludeTags=mysql
```

**Docker 없을 때:** `@MysqlIntegrationTest` → `@EnabledIf(MysqlDockerCondition#dockerAvailable)` 로 해당 클래스가 **Skip** 됩니다 (`disabled` / not executed). H2 스위트는 그대로 실행됩니다.

**로컬 측정 요약 (Asia/Seoul, Desktop; AWS 아님):** H2 full `-PexcludeTags=mysql` **68/68 PASS**. MySQL concurrency + env를 `--rerun-tasks`로 3회 재실행 → 매번 `:test` 실행, success=1 / conflict=1 / lockFail=0, 중복 RRN rows=1. 상세·포트폴리오 문장은 프로젝트 스토어 보고서 `docs/loanflow-mysql-concurrency-verify.md`를 참고하세요.

문서만 수정하는 작업에서는 테스트 스위트를 다시 실행하지 않을 수 있습니다. 통과 여부는 위 명령으로 로컬에서 확인하세요.

## 프로젝트 구조

```
src/main/java/com/loanflow/
  customer/     controller, service, entity, dto, repository
  loan/         controller, service, entity, dto, repository, enums
  common/       security, crypto, exception, BaseEntity
src/main/resources/   application*.properties
src/test/             H2 테스트 + MySQL Testcontainers IT (tag mysql)
docker-compose.yml, Dockerfile, .env.example
docs/TECHNICAL_DECISIONS.md
```
