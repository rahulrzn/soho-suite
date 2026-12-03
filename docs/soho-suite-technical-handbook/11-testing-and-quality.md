# 11 — Testing Strategy & Quality Assurance

> **Handbook Module:** 11 / Testing & Quality  
> **Source Commit:** `9043d77` on branch `main`  
> **Test Suites:** Backend (124 tests passing) & Frontend (52 tests passing)  
> **Related Diagrams:** [Operational Diagrams](diagrams/operations.md) (Diagram 50)  

---

## 1. Quality Engineering Philosophy

### Level 1 — Beginner Explanation
How do we know Soho Suite works properly and won't crash when a real shopkeeper uses it? 
We don't rely on guesswork or manual clicking. Instead, we write automated tests—tiny robot programs whose only job is to test every feature under every possible condition:
* What if two cashiers sell the last box of coffee at the exact same millisecond? (Concurrency test)
* What if someone uploads an empty spreadsheet? (Validation test)
* What if someone types a fake password or tries to hack another company's data? (Security test)
If any test fails, our build stops immediately until the bug is fixed.

### Level 2 — Technical Explanation
The repository enforces a rigorous testing pyramid spanning unit tests, functional calculation tests, isolated security filter mocks, and full database integration tests executed against real PostgreSQL instances via **Testcontainers**:

```mermaid
flowchart TD
    subgraph TestPyramid["Testing Pyramid"]
        E2E["Integration & Concurrency Tests\n(Testcontainers PostgreSQL, 124 tests)"]
        ServiceTests["Service & Security Tests\n(Role Enforcement, Token Verification Mocks)"]
        UnitTests["Pure Unit & Presentation Tests\n(Vitest 5.1.0, 52 frontend tests)"]
    end
```

---

## 2. Backend Test Architecture (124 Passing Tests)

*Diagram reference:* [Diagram 50 in diagrams/operations.md](diagrams/operations.md#diagram-50-testing-architecture--test-execution-flow)

### 2.1 The Testcontainers Harness
Backend integration tests do not rely on H2 in-memory databases (which differ significantly from PostgreSQL syntax and type handling). Instead, Spring Boot boots a real `postgres:16-alpine` Docker container via Testcontainers:
* Automatically applies all Flyway migrations (`V1` to `V12`).
* Executes queries against real PostgreSQL indexes, foreign keys, and constraints.
* Automatically tears down and prunes the temporary database container upon test suite completion.
* Graceful fallback: Uses `@EnabledIf("isDockerAvailable")` in `BackendApplicationTests.java` to skip container initialization if Docker Desktop is offline, running unit tests in isolation.

### 2.2 Key Backend Test Suites

| Test Suite Class | Test Count | Focus Area & Verified Capabilities |
| :--- | :---: | :--- |
| `BackendApplicationTests.java` | 2 | Context boot, database connection, and race-condition concurrency tests (preventing negative inventory balances). |
| `BusinessMembershipTests.java` | 14 | Workspace member roles, single owner enforcement, and member removal. |
| `BusinessModelTests.java` | 18 | Workspace creation, URL slug uniqueness, currency normalization, and tax metadata. |
| `DatasetAuthorizationTests.java`| 12 | Role gating on dataset uploads (`OWNER`/`MANAGER` allowed, `VIEWER` denied). |
| `DatasetIdempotencyTests.java` | 8 | Verifies `Idempotency-Key` reuse: identical files succeed; modified files throw 409 Conflict. |
| `DatasetFileParserTests.java` | 16 | CSV delimiter detection, XLSX XML parsing, missing value counts, and type guesses. |
| `SalesMetricsCalculatorTests.java`| 10 | Revenue sums, order counts, average order values, and top product rankings. |
| `HealthScoreCalculatorTests.java`| 8 | 5-factor scoring, minimum 3-factor gating rules, and margin target formulas. |
| `InventoryServiceAuthorizationTests.java`| 10 | Stock additions, balance updates, and reorder point alerts. |
| `ExpenseServiceAuthorizationTests.java`| 8 | Outflow validation, currency checks, and spend aggregations. |
| `BusinessCollaborationAuthorizationTests.java`| 8 | Invitation token generation, redemption, and 2-step ownership transfer. |
| `UserProfileTests.java` | 10 | Profile creation, Firebase sync, and email update prevention. |

### 2.3 Concurrency & Race Condition Verification
A critical test in `BackendApplicationTests.java` simulates two concurrent checkout threads attempting to deduct stock simultaneously:

```java
@Test
void concurrentStockReductionsCannotCreateNegativeBalance() throws Exception {
    // Spawns 10 parallel threads attempting to deduct 1 unit from an item with stock = 5
    // Verifies that exactly 5 transactions succeed and 5 throw 400 Bad Request
    // Verifies that the final database balance is exactly 0, never negative
}
```

---

## 3. Frontend Test Architecture (52 Passing Tests)

The frontend test suite is powered by **Vitest 5.1.0** and executes in under 3 seconds without external network dependencies.

### Key Frontend Test Suites

| Test File | Test Count | Focus Area & Verified Capabilities |
| :--- | :---: | :--- |
| `frontend/src/app/routes.test.ts` | 8 | Validates `resolveRoute()` and `hrefForRoute()` across root, nested, and deep-link paths. |
| `frontend/src/api/apiConfig.test.ts` | 6 | Validates `resolveApiBaseUrl()` URL safety (rejects non-HTTP protocols, query strings, fragments). |
| `frontend/src/api/apiTransport.test.ts` | 10 | Validates Bearer token attachment, JSON payload serialization, and `ApiError` mapping. |
| `frontend/src/features/dashboardData.test.ts`| 8 | Validates revenue card metrics and empty state fallbacks. |
| `frontend/src/features/analyticsPresentation.test.ts`| 6 | Validates Recharts tooltip formatting and series visibility toggles. |
| `frontend/src/workspace/membershipRole.test.ts`| 8 | Validates client-side permission checks matching backend RBAC. |
| `frontend/src/workspace/uploadIdempotency.test.ts`| 6 | Validates UUID key retention across file upload retries. |

---

## 4. How to Execute Tests Locally

### Backend Test Execution
Open a terminal in the project root:
```bash
# Run the complete backend test suite (requires Docker Desktop running for Testcontainers)
cd backend
./mvnw test

# On Windows PowerShell:
.\mvnw.cmd test
```

### Frontend Test Execution
Open a second terminal:
```bash
# Run the complete Vitest frontend test suite
cd frontend
npm test

# Run TypeScript compiler type-check
npm run build
```

---

*Continue reading:* [12 — Configuration and Environment](12-configuration-and-environment.md)
