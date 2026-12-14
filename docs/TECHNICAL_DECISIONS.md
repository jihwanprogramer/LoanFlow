# Technical decisions

Notes from implementing LoanFlow’s local/test setup and loan state concurrency. Written against the code in this repo, not aspirational architecture.

---

## 1. H2 for automated tests

**Problem.** Tests need a database. Pointing them at the same MySQL used by `bootRun` / Docker Compose would risk wiping or polluting real local data (Compose volume `loanflow-mysql-data`).

**Choice.** `@ActiveProfiles("test")` + `application-test.properties` → `jdbc:h2:mem:testdb` (`MODE=MySQL`, `ddl-auto=create-drop`). H2 is `testRuntimeOnly` in `build.gradle`.

**Alternatives considered.**

- Shared local MySQL with a throwaway schema: still easy to misconfigure and hit the wrong port/volume.
- Testcontainers MySQL: closer to prod; **now wired** for a separate IT suite (see below).

**Outcome.** Default / H2 suite (`@ActiveProfiles("test")`, optionally `-PexcludeTags=mysql`) still uses in-memory H2. Prod/Compose MySQL volumes are not touched by those tests.

**MySQL Testcontainers (current).** JUnit tag `mysql`, profile `mysql-it`, image `mysql:8.0.41` via `MysqlTestcontainersSupport`. Classes: `LoanApplicationMysqlConcurrencyIT`, `CustomerMysqlConcurrencyIT`, `LoanApplicationMysqlStatePolicyIT`, `CustomerMysqlDuplicatePolicyIT`, `MysqlEnvironmentIT`. Run with `.\gradlew.bat test -PincludeTags=mysql` (Docker required; otherwise those tests Skip). Does **not** use AWS/ops DB or the Compose `loanflow-mysql-data` volume.

---

## 2. Pessimistic write lock on loan state mutations

**Problem.** `cancel`, `startReview`, and `submitReviewResult` each: read row → check status in the entity → save. Two concurrent transactions can both observe `UNDER_REVIEW` (or `SUBMITTED`) and both pass the check; last writer wins (e.g. APPROVED then REJECTED, or cancel vs startReview). Entity rules alone do not serialize those reads.

**Choice.** `LoanApplicationRepository.findByIdForUpdate` with `@Lock(PESSIMISTIC_WRITE)`, used only from:

- `cancelApplication`
- `startReview`
- `submitReviewResult`

Reads and `registerApplication` still use plain `findById` / insert. After the lock is held, existing entity methods (`cancel()`, `approve()`, …) still enforce the status machine. The concurrent loser typically gets `InvalidStateException` → existing `GlobalExceptionHandler` → HTTP 409. No new exception type, no API/DTO change.

**Why not optimistic `@Version`?**

- Would add a schema column (`ddl-auto=update` on MySQL).
- We wanted to avoid an unnecessary entity/DB schema change for this fix.
- Pessimistic lock fits “one row, short critical section, status machine” inside the existing `@Transactional` methods.

**Why not lock every repository method?** No confirmed race on list/get/register; locking blindly would only add contention.

**Outcome.** Concurrent approve+reject and duplicate cancel are covered by `LoanApplicationConcurrencyTest` on H2 (ExecutorService + CountDownLatch; each call goes through the Spring service proxy so each worker gets its own transaction). Customer RRN duplicates were already handled by UNIQUE(`residentRegistrationNumberHmac`) + `DataIntegrityViolationException` → `DuplicateResourceException` (409); that path was not replaced with row locks.

---

## 3. What the concurrency tests cover (and what they don’t)

**Covered (as written):**

- Same application: concurrent `APPROVED` vs `REJECTED` → exactly one success, one `InvalidStateException`, final status one of the two terminals.
- Same application: concurrent cancel vs startReview → one success, one conflict.
- Same application: two cancels → one success, final `CANCELLED`.
- Customer: concurrent duplicate RRN register → one row persisted; sequential duplicate still throws.

**Limits / honesty:**

- Latches start workers together; they do **not** instrument mid-transaction overlap.
- Winner order is nondeterministic (assert `isIn` where needed).
- H2 `SELECT … FOR UPDATE` alone is not a substitute for MySQL; the same scenarios are also covered on MySQL 8.0.41 via Testcontainers ITs (`*MysqlConcurrencyIT`), which assert `lockFailures=0` separately from `InvalidStateException` conflicts.
- Neither suite is a production load test.
- `multipleApplicationsPerCustomer_allowed` in the loan concurrency class is a **business-rule** check (multi-apply allowed), not a concurrency race.

---

## 4. Local vs Docker DB / RRN crypto (current implementation)

**RRN path (implemented today).** `CustomerService` → `RrnCryptoService`: HMAC-SHA256 for uniqueness (`residentRegistrationNumberHmac`, UNIQUE + `DataIntegrityViolationException` → 409), AES-256-GCM ciphertext in `residentRegistrationNumberEncrypted`, responses go through decrypt + `maskRrn`. Keys: `RRN_ENCRYPTION_KEY` (Base64 32-byte), `RRN_HMAC_SECRET` via `@Value` defaults empty.

**Problem (DB connectivity).** Compose publishes MySQL as `3307:3306`, while the app container must use hostname `mysql:3306`. Early host URL on `3306` broke `bootRun` against Compose.

**Choice.** Local defaults → `jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3307}/...`, user `${DB_USERNAME:root}`, password `${DB_PASSWORD}`. Compose overrides `SPRING_DATASOURCE_*` to `mysql:3306` and sets `SPRING_PROFILES_ACTIVE=prod`. `spring.profiles.default=local`: bootRun may omit RRN keys (startup OK; crypto methods fail closed). Prod/Compose require both keys at startup (`RrnCryptoService` init).

**Outcome.** Host tools use mapped `3307`; containers use the Compose network. `.env.example` lists placeholders only (Compose loads `.env`; `bootRun` does not).

---

## 5. Testing layers

| Layer | Role |
|-------|------|
| Service unit + Mockito | Transition rules without HTTP/DB |
| Controller MockMvc + `@MockitoBean` | Status codes / JSON / exception mapping |
| API IT on H2 | Full stack persistence paths |
| Concurrency on H2 | Lock + UNIQUE behavior under threads |
| MySQL Testcontainers IT (`tag=mysql`) | Same concurrency/state/duplicate scenarios on MySQL 8.0.41 |

Controller tests mock services on purpose so they don’t duplicate service assertions. ITs do not mock services.
