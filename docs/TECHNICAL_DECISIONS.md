# Technical decisions

Notes from implementing LoanFlow’s local/test setup and loan state concurrency. Written against the code in this repo, not aspirational architecture.

---

## 1. H2 for automated tests

**Problem.** Tests need a database. Pointing them at the same MySQL used by `bootRun` / Docker Compose would risk wiping or polluting real local data (Compose volume `loanflow-mysql-data`).

**Choice.** `@ActiveProfiles("test")` + `application-test.properties` → `jdbc:h2:mem:testdb` (`MODE=MySQL`, `ddl-auto=create-drop`). H2 is `testRuntimeOnly` in `build.gradle`.

**Alternatives considered.**

- Shared local MySQL with a throwaway schema: still easy to misconfigure and hit the wrong port/volume.
- Testcontainers MySQL: closer to prod, but heavier and not wired in this project.

**Outcome.** Existing Spring Boot tests (unit slices that boot the context, MockMvc, IT, concurrency) run against an in-memory DB. Prod/Compose MySQL is not touched by `./gradlew test`.

**Not verified here:** bit-for-bit lock/SQL parity between H2 and MySQL 8 under every workload.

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
- H2 `SELECT … FOR UPDATE` behavior is good enough for CI here; it is **not** a substitute for load-testing MySQL in production.
- `multipleApplicationsPerCustomer_allowed` in the loan concurrency class is a **business-rule** check (multi-apply allowed), not a concurrency race.

---

## 4. Local vs Docker DB / RRN keys (related config)

**Problem.** Compose publishes MySQL as `3307:3306`, while the app container must use hostname `mysql:3306`. Early `application.properties` pointed at `localhost:3306`, which broke host `bootRun` against Compose.

**Choice.** Local defaults → `localhost:3307` (and optional `DB_HOST`/`DB_PORT`). Compose overrides datasource URL to `mysql:3306` and sets `SPRING_PROFILES_ACTIVE=prod`. `spring.profiles.default=local` so bootRun can start without RRN keys; crypto calls fail closed instead of storing plaintext RRN. Prod/Compose require keys at startup.

**Outcome.** Clear split: host tools hit mapped port; containers hit the service network. Documented in `.env.example` (placeholders only).

---

## 5. Testing layers

| Layer | Role |
|-------|------|
| Service unit + Mockito | Transition rules without HTTP/DB |
| Controller MockMvc + `@MockitoBean` | Status codes / JSON / exception mapping |
| API IT on H2 | Full stack persistence paths |
| Concurrency on H2 | Lock + UNIQUE behavior under threads |

Controller tests mock services on purpose so they don’t duplicate service assertions. ITs do not mock services.
