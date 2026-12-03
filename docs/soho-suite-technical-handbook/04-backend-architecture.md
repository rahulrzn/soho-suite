# 04 — Backend Architecture & Service Engineering

> **Handbook Module:** 04 / Backend Architecture  
> **Source Commit:** `9043d77` on branch `main`  
> **Source Root:** `backend/`  
> **Related Diagrams:** [Backend Architecture Diagrams](diagrams/backend.md) (Diagrams 10 to 15)  

---

## 1. Overview and Technology Stack

### Level 1 — Beginner Explanation
The backend is the engine room of Soho Suite. While the frontend handles how things look, the backend does the heavy lifting: verifying user identities, checking business permissions, parsing 20,000-row spreadsheets, tracking inventory balances, calculating complex profit margins, and saving everything safely in the database. It is built using Java and the Spring Boot framework—the same rock-solid technology used by major banks and tech enterprises.

### Level 2 — Technical Explanation
The backend is built on **Java 25** and **Spring Boot 4.1.1**, structured as a **Modular Monolith**. It utilizes:
* **Spring Web MVC:** Non-blocking, RESTful HTTP controllers operating over embedded Apache Tomcat.
* **Spring Security:** Stateless security filter chain utilizing custom Bearer token interception.
* **Spring Data JPA & Hibernate:** Object-Relational Mapping (ORM) and repository abstractions.
* **Firebase Admin SDK 9.11.0:** Cryptographic public-key verification of client-issued JWT tokens.
* **Flyway 10.x:** Relational database schema migrations (V1 through V12).
* **Lombok 1.18.36:** Compile-time boilerplate generation for models and DTOs.

---

## 2. Modular Monolith Architecture & Package Decomposition

*Diagram reference:* [Diagram 10 in diagrams/backend.md](diagrams/backend.md#diagram-10-backend-package--module-dependency-diagram)

The backend code resides in `backend/src/main/java/com/sohosuite/backend/` and is partitioned into high-cohesion, low-coupling domain packages:

```text
com.sohosuite.backend/
├── BackendApplication.java         # Spring Boot entry point (@SpringBootApplication)
├── config/                         # Cross-cutting infrastructure beans
│   ├── FirebaseConfig.java         # FirebaseApp initialization (credentials / SDK)
│   └── SecurityConfig.java         # SecurityFilterChain, CORS, and stateless policy
├── security/                       # Authentication & Identity filters
│   ├── FirebaseBearerTokenFilter.java # Intercepts & decodes 'Authorization: Bearer'
│   ├── FirebaseTokenVerifier.java     # Validates signatures with Firebase Admin SDK
│   ├── FirebaseEmailPolicy.java       # Mandates verified email address
│   └── VerifiedFirebaseIdentity.java  # Principal object stored in SecurityContext
├── exception/                      # Error handling & RFC-7807 responses
│   ├── GlobalExceptionHandler.java    # @ControllerAdvice mapping domain exceptions
│   └── *.java                         # Domain exceptions (NotFound, AccessDenied, etc.)
├── user/                           # User domain (Profiles & synchronization)
│   ├── controller/UserController.java
│   ├── service/UserService.java
│   ├── repository/UserRepository.java
│   └── entity/User.java
├── business/                       # Workspace & tenancy domain
│   ├── controller/BusinessController.java
│   ├── service/BusinessService.java
│   ├── repository/*.java           # Business, Membership, Location, Tax repos
│   └── entity/*.java               # Business, BusinessMembership, etc.
├── collaboration/                  # Team invitations & ownership handshakes
│   ├── controller/BusinessInvitationController.java
│   ├── controller/OwnershipTransferController.java
│   └── service/BusinessCollaborationService.java
├── dataset/                        # File ingestion & schema staging
│   ├── controller/DatasetController.java
│   ├── service/DatasetService.java
│   ├── service/DatasetFileParser.java # Streaming CSV / safe SAX XLSX parser
│   ├── repository/DatasetRepository.java
│   └── entity/Dataset.java & DatasetRow.java
├── analytics/                      # Sales telemetry & health score engine
│   ├── controller/AnalyticsController.java
│   ├── service/AnalyticsService.java
│   ├── service/SalesMetricsCalculator.java # Pure functional metric calculator
│   ├── service/HealthScoreCalculator.java  # Weighted 5-factor scoring
│   └── entity/DatasetAnalyticsConfiguration.java
├── inventory/                      # Product catalog & stock balances
│   ├── controller/InventoryController.java
│   ├── service/InventoryService.java
│   └── entity/InventoryItem.java & InventoryMovement.java
├── expense/                        # Operating outflows & category ledger
│   ├── controller/ExpenseController.java
│   ├── service/ExpenseService.java
│   └── entity/BusinessExpense.java
├── activity/                       # Append-only audit trail
│   ├── controller/BusinessActivityController.java
│   ├── service/BusinessActivityService.java
│   └── entity/BusinessActivityEvent.java
└── report/                         # CSV export & financial summaries
    ├── ReportExportController.java
    └── ReportExportService.java
```

---

## 3. Spring Security Filter Chain & Token Verification

*Diagram reference:* [Diagram 11 in diagrams/backend.md](diagrams/backend.md#diagram-11-spring-boot-request-lifecycle) and [Diagram 18 in diagrams/authentication-security.md](diagrams/authentication-security.md#diagram-18-token-verification--rejection-flow)

Configured inside `SecurityConfig.java`:
1. **Stateless Session Management:** `SessionCreationPolicy.STATELESS` ensures Spring Boot creates no HTTP session cookies.
2. **CORS Enforcement:** Reads allowed origins from `${CORS_ALLOWED_ORIGINS}`. Explicitly permits `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS` while allowing headers: `Authorization`, `Content-Type`, and `Idempotency-Key`.
3. **Filter Placement:** `FirebaseBearerTokenFilter` is positioned directly after `SecurityContextHolderFilter`:
   * Extracts the `Authorization: Bearer <JWT>` header.
   * Invokes `FirebaseTokenVerifier.verifyToken(token)`.
   * Checks token validity, issuer, expiration, and ensures `email_verified == true`.
   * Instantiates a `VerifiedFirebaseIdentity` principal and places it into `SecurityContextHolder`.
4. **Standardized Rejections:** Unauthenticated calls receive HTTP 401 with standard JSON error structures (`{"code": "UNAUTHORIZED", "message": "..."}`).

---

## 4. Layered Request Execution Pattern

*Diagram reference:* [Diagram 12 in diagrams/backend.md](diagrams/backend.md#diagram-12-backend-layered-architecture-diagram)

Every business request follows an identical four-tier progression:

```text
HTTP Request
  │
  ▼
[1. Controller]  ──> Validates DTO annotations (@NotNull, @Positive)
  │
  ▼
[2. Service]     ──> Enforces workspace role (OWNER/MANAGER/VIEWER)
  │                   Manages database transaction (@Transactional)
  ▼
[3. Calculator]  ──> Executes pure mathematical/parsing logic
  │
  ▼
[4. Repository]  ──> Runs SQL query scoped by business_id
  │
  ▼
Database Return
```

### Defensive Multi-Tenant Authorization Pattern
Rather than relying on error-prone controller annotations, domain services explicitly verify tenant authorization on every invocation:

```java
// Example from DatasetService.java
private BusinessMembership verifyMemberAccess(Long businessId, String firebaseUid, BusinessRole... requiredRoles) {
    BusinessMembership membership = membershipRepository
        .findByBusinessIdAndUserFirebaseUid(businessId, firebaseUid)
        .orElseThrow(() -> new BusinessAccessDeniedException("Access denied to business workspace"));
        
    if (!hasRequiredRole(membership.getRole(), requiredRoles)) {
        throw new BusinessAccessDeniedException("Insufficient role permissions for this operation");
    }
    return membership;
}
```

---

## 5. File Ingestion & Memory-Safe Parsing (`DatasetFileParser.java`)

*Diagram reference:* [Diagram 38 in diagrams/data-analytics.md](diagrams/data-analytics.md#diagram-38-dataset-ingestion--in-memory-pipeline)

To operate reliably within Render's free tier (512 MB cgroup memory ceiling), dataset parsing avoids loading large entire DOM trees into memory:
* **CSV Files:** Parsed line-by-line using a Java UTF-8 streaming reader. Delimiters (commas, tabs, semicolons) are detected dynamically.
* **XLSX Files:** Parsed using safe XML event stream readers with all XML External Entity (XXE) resolution and DTD processing disabled to prevent XML injection attacks. It reads the first worksheet only and enforces a hard limit of 2,000 ZIP entries and 40 MB of expanded content.
* **Row Storage:** The first 100 preview rows are converted into JSON string arrays and persisted into `public.dataset_row`, ensuring instant paging without reading from disk.

---

## 6. Centralized Error Handling (`GlobalExceptionHandler.java`)

*Diagram reference:* [Diagram 15 in diagrams/backend.md](diagrams/backend.md#diagram-15-error-handling-and-validation-flow)

All exceptions thrown across the backend are caught by `GlobalExceptionHandler`:

| Exception Class | HTTP Status | Error Code | Example Response Payload |
| :--- | :--- | :--- | :--- |
| `MethodArgumentNotValidException` | 400 Bad Request | `VALIDATION_ERROR` | `{"code": "VALIDATION_ERROR", "message": "Invalid input", "errors": {"sku": "must not be blank"}}` |
| `BusinessRequestException` | 400 Bad Request | `BAD_REQUEST` | `{"code": "BAD_REQUEST", "message": "File exceeds 5MB limit"}` |
| `InvalidFirebaseTokenException` | 401 Unauthorized | `UNAUTHORIZED` | `{"code": "UNAUTHORIZED", "message": "Token has expired"}` |
| `BusinessAccessDeniedException` | 403 Forbidden | `ACCESS_DENIED` | `{"code": "ACCESS_DENIED", "message": "Access is denied"}` |
| `BusinessNotFoundException` | 404 Not Found | `NOT_FOUND` | `{"code": "NOT_FOUND", "message": "Dataset not found"}` |
| `DatasetIdempotencyConflictException`| 409 Conflict | `IDEMPOTENCY_CONFLICT` | `{"code": "IDEMPOTENCY_CONFLICT", "message": "Key reused with different file"}` |
| `General / Unhandled Exception` | 500 Internal Error | `INTERNAL_ERROR` | `{"code": "INTERNAL_ERROR", "message": "An unexpected server error occurred"}` |

---

*Continue reading:* [05 — Database Architecture](05-database-architecture.md)
