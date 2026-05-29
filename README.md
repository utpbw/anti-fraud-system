# Anti-Fraud System

A Spring Boot REST service that classifies financial transactions as **ALLOWED**, **MANUAL_PROCESSING**, or **PROHIBITED** using a layered rule engine: self-adjusting amount thresholds (tuned by SUPPORT feedback), a persistent stolen-card / suspicious-IP blacklist, and correlation rules that flag cards used from more than two unique IPs or world regions within the last hour. User management is secured with HTTP Basic authentication and a three-tier role model (ADMINISTRATOR, MERCHANT, SUPPORT).

---

## Tech stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 |
| Framework | Spring Boot 3.x |
| Security | Spring Security 6 (HTTP Basic, stateless) |
| Persistence | Spring Data JPA + H2 (file-backed) |
| Validation | Jakarta Bean Validation 3 |
| Build | Gradle 8 |

---

## How to run

```bash
./gradlew :Anti-Fraud_System-task:bootRun
```

The server starts on **port 28852**.  
The H2 database is stored at `../service_db.mv.db` (relative to the task directory) and survives restarts.

---

## API reference

### Auth endpoints

| Method | URL | Role required | Description |
|--------|-----|--------------|-------------|
| `POST` | `/api/auth/user` | Anyone | Register a new user |
| `GET` | `/api/auth/list` | ADMINISTRATOR, SUPPORT | List all users sorted by ID |
| `DELETE` | `/api/auth/user/{username}` | ADMINISTRATOR | Delete a user |
| `PUT` | `/api/auth/role` | ADMINISTRATOR | Assign MERCHANT or SUPPORT role |
| `PUT` | `/api/auth/access` | ADMINISTRATOR | Lock or unlock a user |

### Anti-fraud endpoints

| Method | URL | Role required | Description |
|--------|-----|--------------|-------------|
| `POST` | `/api/antifraud/transaction` | MERCHANT | Validate a transaction |
| `PUT` | `/api/antifraud/transaction` | SUPPORT | Submit feedback for a transaction |
| `GET` | `/api/antifraud/history` | SUPPORT | Full transaction history (ID-ascending) |
| `GET` | `/api/antifraud/history/{number}` | SUPPORT | History for one card number |
| `POST` | `/api/antifraud/suspicious-ip` | SUPPORT | Add an IP to the blacklist |
| `DELETE` | `/api/antifraud/suspicious-ip/{ip}` | SUPPORT | Remove an IP from the blacklist |
| `GET` | `/api/antifraud/suspicious-ip` | SUPPORT | List blacklisted IPs (ID-ascending) |
| `POST` | `/api/antifraud/stolencard` | SUPPORT | Add a card number to the blacklist |
| `DELETE` | `/api/antifraud/stolencard/{number}` | SUPPORT | Remove a card from the blacklist |
| `GET` | `/api/antifraud/stolencard` | SUPPORT | List stolen card numbers (ID-ascending) |

---

## Key request / response examples

### Register a user

```
POST /api/auth/user
```
```json
{ "name": "John Doe", "username": "johndoe", "password": "secret" }
```
```json
201 Created
{ "id": 1, "name": "John Doe", "username": "johndoe", "role": "ADMINISTRATOR" }
```
> The **first** registered user becomes ADMINISTRATOR (unlocked). All subsequent users receive the MERCHANT role and are **locked** until an ADMINISTRATOR unlocks them.

---

### Validate a transaction

```
POST /api/antifraud/transaction
Authorization: Basic <merchant-credentials>
```
```json
{
  "amount": 850,
  "ip": "192.168.1.1",
  "number": "4000008449433403",
  "region": "EAP",
  "date": "2022-01-22T16:04:00"
}
```
```json
200 OK
{ "result": "MANUAL_PROCESSING", "info": "amount" }
```

Multiple reasons are sorted alphabetically and joined with `, `:
```json
{ "result": "PROHIBITED", "info": "amount, card-number, ip" }
```

---

### Submit feedback

```
PUT /api/antifraud/transaction
Authorization: Basic <support-credentials>
```
```json
{ "transactionId": 7, "feedback": "ALLOWED" }
```
```json
200 OK
{
  "transactionId": 7,
  "amount": 210,
  "ip": "192.168.1.1",
  "number": "4000008449433403",
  "region": "EAP",
  "date": "2022-01-22T16:04:00",
  "result": "MANUAL_PROCESSING",
  "feedback": "ALLOWED"
}
```

---

### Change a user's role

```
PUT /api/auth/role
Authorization: Basic <administrator-credentials>
```
```json
{ "username": "johndoe", "role": "SUPPORT" }
```
```json
200 OK
{ "id": 2, "name": "John Doe", "username": "johndoe", "role": "SUPPORT" }
```

---

### Lock / unlock a user

```
PUT /api/auth/access
Authorization: Basic <administrator-credentials>
```
```json
{ "username": "johndoe", "operation": "UNLOCK" }
```
```json
200 OK
{ "status": "User johndoe unlocked!" }
```

---

## Validation rules

### Transaction fields

| Field | Rule |
|-------|------|
| `amount` | Long, ≥ 1 |
| `ip` | Valid IPv4 (four octets 0–255) |
| `number` | Exactly 16 digits, passes Luhn checksum |
| `region` | One of `EAP`, `ECA`, `HIC`, `LAC`, `MENA`, `SA`, `SSA` |
| `date` | `yyyy-MM-ddTHH:mm:ss` |

### Transaction result logic

| Condition | Level | Info token |
|-----------|-------|-----------|
| `amount ≤ maxAllowed` | ALLOWED | `none` |
| `maxAllowed < amount ≤ maxManual` | MANUAL_PROCESSING | `amount` |
| `amount > maxManual` | PROHIBITED | `amount` |
| IP in suspicious-IP blacklist | PROHIBITED | `ip` |
| Card in stolen-card blacklist | PROHIBITED | `card-number` |
| Exactly 2 distinct IPs (≠ current) for same card in last hour | MANUAL_PROCESSING | `ip-correlation` |
| More than 2 distinct IPs for same card in last hour | PROHIBITED | `ip-correlation` |
| Exactly 2 distinct regions (≠ current) for same card in last hour | MANUAL_PROCESSING | `region-correlation` |
| More than 2 distinct regions for same card in last hour | PROHIBITED | `region-correlation` |

When multiple conditions fire, PROHIBITED reasons take precedence over MANUAL_PROCESSING reasons; `info` contains only the reasons at the winning level, sorted alphabetically.

**Initial limits:** `maxAllowed = 200`, `maxManual = 1500`

### Feedback limit-adjustment table

| Transaction result | Feedback | Adjustment |
|--------------------|----------|-----------|
| ALLOWED | MANUAL_PROCESSING | ↓ maxAllowed |
| ALLOWED | PROHIBITED | ↓ maxAllowed, ↓ maxManual |
| MANUAL_PROCESSING | ALLOWED | ↑ maxAllowed |
| MANUAL_PROCESSING | PROHIBITED | ↓ maxManual |
| PROHIBITED | ALLOWED | ↑ maxAllowed, ↑ maxManual |
| PROHIBITED | MANUAL_PROCESSING | ↑ maxManual |
| Any | Same as result | 422 Unprocessable Entity |

Formulas (rounded up with ⌈ ⌉):

```
↑  new = ⌈ 0.8 × current + 0.2 × transaction_amount ⌉
↓  new = ⌈ 0.8 × current − 0.2 × transaction_amount ⌉
```

### Other validation

| Endpoint | Rule |
|----------|------|
| `POST /api/auth/user` | `name`, `username`, `password` must be non-blank; 409 if username taken |
| `PUT /api/auth/role` | Role must be `MERCHANT` or `SUPPORT`; 409 if already assigned |
| `PUT /api/auth/access` | ADMINISTRATOR cannot be locked (400); 404 if user not found |
| `POST/DELETE /api/antifraud/suspicious-ip` | Must be valid IPv4; 409/404 as appropriate |
| `POST/DELETE /api/antifraud/stolencard` | Must be 16-digit Luhn-valid; 409/404 as appropriate |
| `GET /api/antifraud/history/{number}` | Card must be Luhn-valid (400); 404 if no records found |
| `PUT /api/antifraud/transaction` | Feedback must be ALLOWED/MANUAL_PROCESSING/PROHIBITED (400); 409 if already set; 404 if transaction unknown |

---

## How to run the tests

```bash
./gradlew :Anti-Fraud_System-task:test
```

The test suite (`AntiFraudTest.java`) starts the full Spring Boot application on port 28852, runs 156 integration tests covering all endpoints, role rules, persistence across restarts, and the adaptive-limit feedback loop.
