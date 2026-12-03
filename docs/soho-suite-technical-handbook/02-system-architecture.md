# 02 — System Architecture & C4 Models

> **Handbook Module:** 02 / System Architecture  
> **Source Commit:** `9043d77` on branch `main`  
> **Related Diagrams:** [System Architecture Diagrams](diagrams/system-architecture.md) (Diagrams 1 to 4)  

---

## 1. High-Level Architectural Vision

### Level 1 — Beginner Explanation
Soho Suite is built like a modern airport:
* The **Terminal Building (Frontend):** This is where passengers arrive. It's fast, beautifully designed, and runs directly inside the user's web browser on their phone or laptop.
* **Security & Border Control (Firebase Authentication):** Checks passports and gives verified travelers a digital wristband (token).
* **The Flight Control Tower (Backend):** The Spring Boot server running in a cloud container. It checks the wristbands, routes planes (requests), coordinates baggage (data files), and computes statistics.
* **The Cargo Warehouse (PostgreSQL Database):** A secure, cloud-based filing cabinet that stores records in private, labeled storage rooms for each business.

### Level 2 — Technical Explanation
Soho Suite follows a **Decoupled Client-Server Architecture** operating as a **Stateless Modular Monolith**. The frontend is an independently compiled Single Page Application (SPA), while the backend is a Spring Boot application running on Java 25.

```mermaid
flowchart LR
    Browser["React 19 Frontend\n(Cloudflare Pages CDN)"] -->|HTTPS + Bearer JWT| API["Spring Boot 4.1.1 API\n(Render Docker Container)"]
    API -->|HikariCP / JDBC TLS| DB[("PostgreSQL 16+\n(Neon Database)")]
    Browser -->|Direct Identity Flow| FB["Google Firebase Auth"]
    API -->|Verify Public Key Signatures| FB
```

---

## 2. The C4 Architectural Model

We document Soho Suite using the industry-standard **C4 model** (Context, Containers, Components, Code):

### 2.1 C4 Level 1: System Context
*Diagram reference:* [Diagram 1 in diagrams/system-architecture.md](diagrams/system-architecture.md#diagram-1-system-context-diagram-c4-level-1)

The system context defines Soho Suite's external boundaries:
1. **Primary Actors:**
   * **Business Owner:** Full administrative authority over workspaces, datasets, inventory, settings, and ownership transfers.
   * **Store Manager:** Day-to-day operational execution (uploading datasets, adjusting stock, logging expenses, inviting staff).
   * **Viewer / Accountant:** Read-only access to KPI telemetry, balance summaries, and CSV reports.
2. **External Cloud Systems:**
   * **Google Firebase:** Identity Provider (IdP) handling credential exchange, password resets, and token issuance.
   * **Cloudflare Pages:** Global Edge CDN serving compiled static HTML/JS/CSS assets.
   * **Render Cloud:** Hosting platform running the backend Docker container under Linux cgroups.
   * **Neon PostgreSQL:** Serverless cloud relational database providing persistent multi-tenant storage.

---

### 2.2 C4 Level 2: Container Model
*Diagram reference:* [Diagram 2 in diagrams/system-architecture.md](diagrams/system-architecture.md#diagram-2-container-diagram-c4-level-2)

The application executes across four distinct runtime containers:

| Container | Technology | Runtime Host | Communication Protocol |
| :--- | :--- | :--- | :--- |
| **Web Single Page App** | React 19, TypeScript, Vite, Tailwind CSS v4 | Client Browser Engine (V8, JavaScriptCore) | HTTPS / JSON |
| **Identity Service** | Google Firebase Authentication | Google Cloud Identity Infrastructure | HTTPS / REST / RS256 JWT |
| **Backend REST API** | Java 25, Spring Boot 4.1.1, Tomcat | Render Linux Container (512MB RAM cap) | HTTPS / JSON / Streaming CSV |
| **Relational Database** | PostgreSQL 16+ | Neon Managed Cloud | JDBC / TLS 1.3 (Port 5432) |

---

### 2.3 C4 Level 3: Component Model
*Diagram reference:* [Diagram 3 in diagrams/system-architecture.md](diagrams/system-architecture.md#diagram-3-component-diagram-c4-level-3)

Within the Spring Boot backend container, the application is decomposed into cohesive domain components:
* **Web MVC Layer:** REST controllers (`BusinessController.java`, `DatasetController.java`, `AnalyticsController.java`, etc.) accepting JSON requests and enforcing `@Valid` constraints.
* **Security Layer:** `FirebaseBearerTokenFilter.java` and `FirebaseTokenVerifier.java` validating incoming tokens and populating `SecurityContextHolder`.
* **Domain Service Layer:** Transactional services (`@Service @Transactional`) executing business logic, enforcing tenant permissions, and coordinating calculations.
* **Persistence Layer:** Spring Data JPA repositories interfacing with Hibernate and PostgreSQL.

---

## 3. Four-Tier Layered Architecture

*Diagram reference:* [Diagram 4 in diagrams/system-architecture.md](diagrams/system-architecture.md#diagram-4-high-level-application-architecture-layered-view)

```mermaid
flowchart TD
    Tier1["Tier 1: Presentation Tier\nReact 19, Tailwind CSS v4, Recharts, Client-Side Router"] --> Tier2["Tier 2: API & Security Tier\nCORS Filter, FirebaseBearerTokenFilter, REST Controllers"]
    Tier2 --> Tier3["Tier 3: Domain & Business Logic Tier\nServices, Calculators, File Parsers, Audit Trail"]
    Tier3 --> Tier4["Tier 4: Relational Persistence Tier\nSpring Data JPA, Flyway Engine, PostgreSQL Tables"]
```

### Component Responsibility Matrix

1. **Presentation Tier (`frontend/src/`):**
   * Manages user interactions, form validation, and reactive UI updates.
   * Employs token interception to transparently inject Firebase JWTs on every API call.
   * Isolates routes using a lightweight router (`routes.ts`) with zero third-party routing bloat.
2. **API & Security Tier (`backend/src/main/java/.../security/` and `controller/`):**
   * Terminates incoming HTTP requests.
   * Evaluates CORS origins against `${CORS_ALLOWED_ORIGINS}`.
   * Verifies RS256 token signatures against Google public X.509 certificates.
   * Translates unhandled exceptions into RFC-7807 compliant JSON problem details.
3. **Domain Service Tier (`backend/src/main/java/.../service/`):**
   * Acts as the transactional authority (`@Transactional`).
   * Enforces business access policies (e.g. verifying that caller `UID` has `OWNER` or `MANAGER` role for the target business).
   * Executes deterministic computations via `SalesMetricsCalculator.java` and `HealthScoreCalculator.java`.
4. **Persistence Tier (`backend/src/main/java/.../repository/` and `entity/`):**
   * Encapsulates SQL interaction via Spring Data JPA.
   * Applies schema migrations sequentially (`V1` to `V12`) via Flyway.
   * Restricts every database query by `business_id` to guarantee tenant isolation.

---

*Continue reading:* [03 — Frontend Architecture](03-frontend-architecture.md)
