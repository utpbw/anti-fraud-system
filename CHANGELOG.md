# Changelog

All notable changes to this project are documented here.  
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

---

## [Stage 6] — Feedback

### Added
- `PUT /api/antifraud/transaction` (SUPPORT only) — accepts `{ transactionId, feedback }` and adjusts fraud-detection thresholds using ceiling-formula increase/decrease rules.
- `GET /api/antifraud/history` (SUPPORT only) — returns all transactions sorted by ID ascending.
- `GET /api/antifraud/history/{number}` (SUPPORT only) — returns transactions for a specific card number; 400 on invalid Luhn, 404 if none found.
- `TransactionLimits` entity — singleton DB row (id=1) persisting `maxAllowed` (default 200) and `maxManual` (default 1500) across application restarts.
- `FeedbackRequest` DTO.

### Changed
- `TransactionRecord` gains `result` (set at validation time) and `feedback` (empty string until set) fields.
- `TransactionRecord.getId()` serialises as `"transactionId"` in JSON via `@JsonProperty`.
- `TransactionRepository` gains `findAllByOrderByIdAsc` and `findByNumberOrderByIdAsc`.
- `POST /api/antifraud/transaction` now reads thresholds from `TransactionLimits` instead of using hardcoded constants.
- `SecurityConfig` adds SUPPORT-only guards for `PUT /api/antifraud/transaction` and `GET /api/antifraud/history/**`.

### Error codes
| Condition | Status |
|-----------|--------|
| Invalid feedback value | 400 |
| Transaction not found | 404 |
| Feedback already set | 409 |
| Feedback equals transaction result | 422 |

---

## [Stage 5] — Rule-based system

### Added
- `TransactionRecord` entity (table `transaction_history`) — stores every transaction regardless of outcome.
- `TransactionRepository` with two JPQL `COUNT(DISTINCT …)` queries for the correlation window `(date − 1 h, date]`.
- IP-correlation rule: 2 distinct IPs → `MANUAL_PROCESSING`; >2 → `PROHIBITED` (reason: `ip-correlation`).
- Region-correlation rule: 2 distinct regions → `MANUAL_PROCESSING`; >2 → `PROHIBITED` (reason: `region-correlation`).

### Changed
- `Transaction` DTO gains `region` (`@NotBlank`, `@Pattern` for EAP/ECA/HIC/LAC/MENA/SA/SSA) and `date` (`@NotNull LocalDateTime`).
- `POST /api/antifraud/transaction` saves the transaction record after computing the result.
- `application.properties` — added `spring.jackson.serialization.write-dates-as-timestamps=false`.

---

## [Stage 4] — Stolen cards & suspicious IPs

### Added
- `ValidationUtils` — static helpers for IPv4 regex and 16-digit Luhn validation.
- `SuspiciousIp` entity + `SuspiciousIpRepository`.
- `StolenCard` entity + `StolenCardRepository`.
- `POST /api/antifraud/suspicious-ip` — add IP to blacklist (SUPPORT only).
- `DELETE /api/antifraud/suspicious-ip/{ip}` — remove IP (SUPPORT only).
- `GET /api/antifraud/suspicious-ip` — list blacklisted IPs sorted by ID (SUPPORT only).
- `POST /api/antifraud/stolencard` — add card number (SUPPORT only).
- `DELETE /api/antifraud/stolencard/{number}` — remove card (SUPPORT only).
- `GET /api/antifraud/stolencard` — list stolen cards sorted by ID (SUPPORT only).

### Changed
- `Transaction` DTO gains `ip` (`@NotBlank`) and `number` (`@NotBlank`); both are format-validated in the controller.
- `TransactionResult` gains `info` field — reason(s) for the decision, sorted alphabetically and joined with `, `; `"none"` when ALLOWED.
- Transaction validation checks IP and card blacklists; PROHIBITED reasons override MANUAL_PROCESSING reasons in the combined `info`.
- `SecurityConfig` adds SUPPORT-only guards for `/api/antifraud/suspicious-ip/**` and `/api/antifraud/stolencard/**`.

---

## [Stage 3] — Authorization

### Added
- `RoleChangeRequest` DTO.
- `LockRequest` DTO.
- `PUT /api/auth/role` (ADMINISTRATOR only) — assigns MERCHANT or SUPPORT; 400 for ADMINISTRATOR/unknown roles, 409 if already assigned.
- `PUT /api/auth/access` (ADMINISTRATOR only) — LOCK / UNLOCK; 400 if target is ADMINISTRATOR, 404 if not found.

### Changed
- `User` entity gains `role` (String) and `locked` (boolean) fields.
- Registration logic: first user → ADMINISTRATOR (unlocked); subsequent users → MERCHANT (locked).
- `UserService.loadUserByUsername` passes `accountLocked(user.isLocked())` to Spring Security — locked users receive 401 via `LockedException`.
- `UserResponse` includes `role`.
- `SecurityConfig` enforces: MERCHANT-only for `POST /transaction`; ADMINISTRATOR-only for DELETE user / PUT role / PUT access; ADMINISTRATOR+SUPPORT for GET list; trailing-slash variants listed explicitly.
- Explicit `AccessDeniedHandler` ensures 403 (not redirect) for wrong-role requests.

---

## [Stage 2] — Authentication

### Added
- `User` JPA entity (table `users`) — id, name, username (unique, lowercase), password (BCrypt).
- `UserRepository` — `findByUsernameIgnoreCase`, `findAllByOrderByIdAsc`.
- `UserRegistrationRequest` DTO with `@NotBlank` on all fields.
- `UserResponse` DTO — id, name, username (no password).
- `UserService` implementing `UserDetailsService`.
- `SecurityConfig` — HTTP Basic, CSRF disabled, `STATELESS` sessions, `PasswordEncoder` bean.
- `RestAuthenticationEntryPoint` — returns 401 instead of a login redirect.
- `POST /api/auth/user` (public) — register user; 201 / 400 / 409.
- `GET /api/auth/list` (authenticated) — list users by ID ascending.
- `DELETE /api/auth/user/{username}` (authenticated) — delete user; 200 / 404.

### Changed
- `POST /api/antifraud/transaction` now requires authentication.
- `build.gradle` — added `spring-boot-starter-security`, `spring-boot-starter-data-jpa`, `h2`.
- `application.properties` — added H2 file datasource (`jdbc:h2:file:../service_db`), JPA settings.

---

## [Stage 1] — Simple transaction validation

### Added
- Spring Boot application on port **28852**.
- `Transaction` DTO — `amount` field (`@NotNull`, `@Min(1)`).
- `TransactionResult` DTO — `result` field.
- `POST /api/antifraud/transaction` — classifies amount: ≤ 200 → ALLOWED, 201–1500 → MANUAL_PROCESSING, > 1500 → PROHIBITED; invalid/missing amount → 400.
- `build.gradle` — added `spring-boot-starter-validation`.
