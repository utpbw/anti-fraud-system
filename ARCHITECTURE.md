# Architecture

---

## Stage 1 — Simple transaction validation

**Goal:** Expose a single `POST /api/antifraud/transaction` endpoint that classifies a transaction amount as ALLOWED, MANUAL_PROCESSING, or PROHIBITED.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  AntiFraudApplication.java      (initial)
  Transaction.java                DTO — amount field with @NotNull @Min(1)
  TransactionController.java      POST /api/antifraud/transaction
  TransactionResult.java          Response DTO — result field
Anti-Fraud System/task/src/resources/
  application.properties          server.port=28852
Anti-Fraud System/task/
  build.gradle                    + spring-boot-starter-validation
```

**API introduced**

| Before | After |
|--------|-------|
| — | `POST /api/antifraud/transaction` → `{ "result": "ALLOWED|MANUAL_PROCESSING|PROHIBITED" }` |

**Notes**
- Amount is `Long` (nullable wrapper) so `@NotNull` catches a missing/null amount before `@Min(1)` runs.
- An empty body `{}`, a string value, or null all reach different Spring validation paths but all produce 400 — handled automatically by Bean Validation + Jackson.

---

## Stage 2 — Authentication

**Goal:** Add HTTP Basic auth backed by a JDBC user store (H2 file DB); expose registration, listing, and deletion endpoints.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  User.java                       JPA entity — id, name, username, password
  UserRepository.java             findByUsernameIgnoreCase, findAllByOrderByIdAsc
  UserRegistrationRequest.java    DTO with @NotBlank on all fields
  UserResponse.java               Public view — id, name, username (no password)
  UserService.java                Implements UserDetailsService; BCrypt passwords
  SecurityConfig.java             HTTP Basic, CSRF off, STATELESS, PasswordEncoder bean
  RestAuthenticationEntryPoint.java  Returns 401 instead of redirect
  UserController.java             POST /api/auth/user, GET /api/auth/list, DELETE /api/auth/user/{username}
Anti-Fraud System/task/
  build.gradle                    + spring-boot-starter-security, spring-boot-starter-data-jpa, h2
  src/resources/application.properties   + spring.datasource.url=jdbc:h2:file:../service_db
```

**API introduced**

| Endpoint | Auth | Status codes |
|----------|------|-------------|
| `POST /api/auth/user` | None | 201 / 400 / 409 |
| `GET /api/auth/list` | Any authenticated | 200 |
| `DELETE /api/auth/user/{username}` | Any authenticated | 200 / 404 |
| `POST /api/antifraud/transaction` | Any authenticated | (same logic) |

**Notes**
- Usernames are stored lowercase — `request.getUsername().toLowerCase()` — so case-insensitive lookup is a simple `findByUsernameIgnoreCase`.
- The `PasswordEncoder` bean lives in `SecurityConfig` only. Putting it there (rather than in `UserService`) breaks the `SecurityConfig → UserService → PasswordEncoder → SecurityConfig` circular dependency; Spring Security auto-discovers the `UserDetailsService` bean.
- `/error` is added to `permitAll()` so Bean Validation failures on protected endpoints return 400, not 401 (Spring Boot re-dispatches to `POST /error`).

---

## Stage 3 — Authorization

**Goal:** Introduce roles (ADMINISTRATOR / MERCHANT / SUPPORT), per-role access control, and user locking.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  RoleChangeRequest.java          DTO — username, role
  LockRequest.java                DTO — username, operation
```

**Files modified**

```
User.java               + role (String), locked (boolean)
UserResponse.java       + role field
UserService.java        registerUser assigns ADMINISTRATOR to first user (MERCHANT + locked otherwise);
                        loadUserByUsername passes accountLocked(user.isLocked()) to Spring Security
SecurityConfig.java     Per-role requestMatchers; explicit AccessDeniedHandler returning 403
UserController.java     + PUT /api/auth/role, PUT /api/auth/access
```

**API / data-model changes**

| Before | After |
|--------|-------|
| `POST /api/auth/user` returns `{id, name, username}` | + `"role"` field |
| `GET /api/auth/list` returns `{id, name, username}` | + `"role"` field |
| All authenticated users can hit any authenticated endpoint | Role-based guards on every endpoint |

**Notes**
- A locked account throws `LockedException` (a subclass of `AuthenticationException`) → handled by `RestAuthenticationEntryPoint` → **401**, not 403. This matches the test expectation that locked merchants see 401, not 403.
- Trailing-slash variants (`/api/antifraud/transaction/`, `/api/auth/access/`, etc.) are added to `requestMatchers` explicitly because Spring Boot 3 does not match trailing slashes by default.

---

## Stage 4 — Stolen cards & suspicious IPs

**Goal:** Manage IP and card blacklists; incorporate them into transaction validation; add `info` field to the transaction response.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  ValidationUtils.java            IPv4 regex + Luhn-16 algorithm (static helpers)
  SuspiciousIp.java               JPA entity — id, ip (unique)
  SuspiciousIpRepository.java     findByIp, findAllByOrderByIdAsc
  StolenCard.java                 JPA entity — id, number (unique)
  StolenCardRepository.java       findByNumber, findAllByOrderByIdAsc
```

**Files modified**

```
Transaction.java        + ip (@NotBlank), number (@NotBlank)
TransactionResult.java  + info field
TransactionController.java  Inject both repos; validate IP/card format;
                            check blacklists; collect alphabetically-sorted reasons;
                            PROHIBITED beats MANUAL_PROCESSING reasons
SecurityConfig.java     + SUPPORT-only guards for /api/antifraud/suspicious-ip/** and /stolencard/**
```

**API / data-model changes**

| Before | After |
|--------|-------|
| Transaction accepts `{ amount }` | + `ip`, `number` |
| Transaction returns `{ result }` | + `info` (e.g. `"amount, ip"`) |
| — | `POST/DELETE/GET /api/antifraud/suspicious-ip` (SUPPORT) |
| — | `POST/DELETE/GET /api/antifraud/stolencard` (SUPPORT) |

**Notes**
- When result is PROHIBITED, only the PROHIBITED-level reasons appear in `info`; MANUAL_PROCESSING-level reasons (e.g. amount in the 201-1500 range) are discarded. This is verified by `trP1`: amount=1000 (MANUAL range) + blacklisted IP → `"ip"`, not `"amount, ip"`.
- `DataIntegrityViolationException` from the unique constraint is caught in the controller and mapped to 409.

---

## Stage 5 — Rule-based system (correlation rules)

**Goal:** Persist all transactions; add `region` and `date` fields; flag cards used from too many distinct IPs or regions in the last hour.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  TransactionRecord.java          JPA entity (table: transaction_history) — amount, ip, number,
                                  region, date (LocalDateTime), result, feedback
  TransactionRepository.java      countDistinctIpsExcluding, countDistinctRegionsExcluding (JPQL)
```

**Files modified**

```
Transaction.java        + region (@NotBlank @Pattern), date (@NotNull LocalDateTime)
TransactionController.java  Inject TransactionRepository; run correlation queries;
                            save record AFTER decision; merge ip-correlation /
                            region-correlation into prohibited/manual reason lists
application.properties  + spring.jackson.serialization.write-dates-as-timestamps=false
```

**API / data-model changes**

| Before | After |
|--------|-------|
| Transaction accepts `{ amount, ip, number }` | + `region`, `date` |
| No transaction history stored | All transactions saved in `transaction_history` |

**Notes**
- Correlation window is `(date − 1 h, date]` — open on the left, closed on the right. The current transaction is saved *after* querying, so it never counts against itself.
- JPQL `COUNT(DISTINCT ...)` works in H2 and avoids loading all rows into memory.
- Region is validated with `@Pattern(regexp = "^(EAP|ECA|HIC|LAC|MENA|SA|SSA)$")` before reaching any service code.

---

## Stage 6 — Feedback

**Goal:** Let SUPPORT specialists submit feedback per transaction; dynamically adjust fraud-detection thresholds based on feedback; expose transaction history endpoints.

**Files added**

```
Anti-Fraud System/task/src/antifraud/
  TransactionLimits.java          JPA entity (singleton id=1) — maxAllowed=200, maxManual=1500
  TransactionLimitsRepository.java
  FeedbackRequest.java            DTO — transactionId, feedback
```

**Files modified**

```
TransactionRecord.java      + result (String), feedback (String, default "");
                            getId() exposed as "transactionId" via @JsonProperty
TransactionRepository.java  + findAllByOrderByIdAsc, findByNumberOrderByIdAsc
TransactionController.java  Read limits from DB instead of constants;
                            PUT /api/antifraud/transaction (feedback + ceiling-formula updates);
                            GET /api/antifraud/history[/{number}]
SecurityConfig.java         + SUPPORT-only guards for PUT /transaction and GET /history/**
```

**API / data-model changes**

| Before | After |
|--------|-------|
| Transaction thresholds hardcoded (200 / 1500) | Read from `transaction_limits` table; persist across restarts |
| — | `PUT /api/antifraud/transaction` (SUPPORT) — feedback + limit update |
| — | `GET /api/antifraud/history` / `GET /api/antifraud/history/{number}` (SUPPORT) |
| `TransactionRecord` has no `result` or `feedback` | Both fields present; `feedback` is `""` until set |

**Notes**
- `getLimits()` uses `findById(1L).orElseGet(save(new TransactionLimits()))` — the entity's field initializers set defaults (200 / 1500) only on first creation; subsequent loads always read from DB.
- The exception case (result == feedback) returns **422 Unprocessable Entity**, not 400, per the spec.
- `@Transactional` on `addFeedback` ensures the limit update and the feedback save are atomic.

---

## Final package map

```
Anti-Fraud System/task/src/
├── antifraud/
│   ├── AntiFraudApplication.java
│   ├── FeedbackRequest.java
│   ├── LockRequest.java
│   ├── RestAuthenticationEntryPoint.java
│   ├── RoleChangeRequest.java
│   ├── SecurityConfig.java
│   ├── StolenCard.java
│   ├── StolenCardRepository.java
│   ├── SuspiciousIp.java
│   ├── SuspiciousIpRepository.java
│   ├── Transaction.java
│   ├── TransactionController.java
│   ├── TransactionLimits.java
│   ├── TransactionLimitsRepository.java
│   ├── TransactionRecord.java
│   ├── TransactionRepository.java
│   ├── TransactionResult.java
│   ├── User.java
│   ├── UserController.java
│   ├── UserRegistrationRequest.java
│   ├── UserRepository.java
│   ├── UserResponse.java
│   ├── UserService.java
│   └── ValidationUtils.java
└── resources/
    └── application.properties
```

---

## Recurring fixes

**Trailing-slash URL variants**  
Spring Boot 3 / Spring Security 6 dropped automatic trailing-slash matching. Every security rule that needed to cover `…/` (e.g. `/api/antifraud/transaction/` for the MERCHANT guard) had to list both the bare path and the slash variant explicitly in `requestMatchers`.

**`/error` in `permitAll()`**  
Spring Boot re-dispatches Bean Validation failures to `POST /error`. Without permitting `/error`, a locked-out or unauthenticated request that triggers validation would return 401 instead of 400. Added once in Stage 2 and never needed again.

**Circular dependency: SecurityConfig ↔ UserService ↔ PasswordEncoder**  
Placing the `PasswordEncoder` bean inside `SecurityConfig` and relying on Spring Security's auto-discovery of `UserDetailsService` beans (rather than injecting `UserService` into `SecurityConfig`) cleanly avoids the cycle. Applied in Stage 2 and carried forward unchanged.

**`GenerationType.AUTO` over `SEQUENCE`**  
Hibernate 6 maps `AUTO` to a `SequenceStyleGenerator` automatically, which works with H2 without requiring a named generator. Using `SEQUENCE` without defining a generator causes a startup error; `AUTO` avoids that.
