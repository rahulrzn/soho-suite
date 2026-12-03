# Soho Suite — System Architecture Diagrams (C4 Models & High-Level Views)

> **Handbook Section:** Diagrams / System Architecture  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Layers:** System Context, Containers, Components, Application Tiers  

This document contains the foundational architectural diagrams for the Soho Suite platform, following the C4 Model methodology (Context, Containers, Components) and high-level structural views.

---

## Diagram 1: System Context Diagram (C4 Level 1)

### Beginner Explanation
The System Context diagram is like a satellite map. It shows who uses Soho Suite (small business owners, managers, staff) and the primary external systems it talks to (Google Firebase for user sign-in, Cloudflare Pages and Render for web hosting, and Neon PostgreSQL for storing data). It shows the highest level boundaries of the system without getting bogged down in internal code.

### Technical Explanation
This Level 1 C4 diagram establishes the system boundaries of Soho Suite. The system interacts with human actors authenticated via Firebase OAuth/email-password tokens, delegates identity claims to Google Firebase Authentication, runs its frontend on Cloudflare Pages CDN edge nodes, executes its backend services within an isolated Docker container on Render Web Services, and persists state in a managed cloud PostgreSQL instance (Neon).

```mermaid
flowchart TD
    subgraph Users["Human Users & Actors"]
        Owner["Business Owner / Admin\n(Full Workspace & Financial Control)"]
        Manager["Store Manager\n(Operations, Datasets, Inventory, Expenses)"]
        Viewer["Staff / Accountant / Viewer\n(Read-Only Dashboards & Reports)"]
    end

    subgraph SohoSuiteBoundary["Soho Suite Platform Boundary"]
        SohoApp["Soho Suite Application\n- React 19 Single Page App\n- Spring Boot 4.1.1 API\n- Business Analytics & Health Engine"]
    end

    subgraph ExternalServices["External Cloud & Identity Providers"]
        Firebase["Google Firebase Authentication\n- Identity Provider (IdP)\n- JWT Token Minting\n- Email Verification Service"]
        NeonDB["Managed PostgreSQL Database (Neon)\n- Cloud Relational Persistence\n- ACID Transactions & Multi-Tenancy"]
    end

    subgraph HostingInfrastructure["Hosting Platforms"]
        Cloudflare["Cloudflare Pages CDN\n- Static Asset Hosting & Edge Caching"]
        Render["Render Web Service\n- Docker Runtime (Free Tier 512MB RAM)\n- Linux Container & Dynamic Port Proxy"]
    end

    Owner -->|HTTPS / Web Browser| Cloudflare
    Manager -->|HTTPS / Web Browser| Cloudflare
    Viewer -->|HTTPS / Web Browser| Cloudflare
    
    Cloudflare -->|Delivers SPA Assets| SohoApp
    SohoApp -->|Sign-in & ID Token Exchange| Firebase
    SohoApp -->|REST API over TLS / Bearer Auth| Render
    Render -->|Encrypted TCP / SSL (Port 5432)| NeonDB
```

---

## Diagram 2: Container Diagram (C4 Level 2)

### Beginner Explanation
The Container diagram zooms in one level. In software architecture, a "container" does not just mean Docker—it means any independently deployable runtime piece of the application (like a web browser app, an API server, or a database). This diagram shows how the React frontend in the user's browser communicates with the Spring Boot server running in a Docker container on Render, and how that server connects to PostgreSQL.

### Technical Explanation
The C4 Level 2 container model outlines the execution topologies, protocols, data formats, and runtime environments of Soho Suite:
1. **Frontend Container:** React 19 SPA running in modern V8/Webkit browsers, communicating over HTTPS with JSON payloads.
2. **Identity Container:** Firebase Auth handling identity lifecycle, public-key token signing, and refresh rotations.
3. **Backend Container:** Eclipse Temurin 25 JRE running Spring Boot 4.1.1 on Linux (Render Docker runtime, memory-capped at 60% of 512MB).
4. **Data Container:** PostgreSQL 16+ relational database executing Flyway-managed relational DDL and storing JSON document rows.

```mermaid
flowchart LR
    subgraph Browser["User Browser Client"]
        SPA["Single Page Application (SPA)\nReact 19 + TypeScript + Vite\nTailwind CSS v4 + Recharts\nRuns in Client V8/Webkit Engine"]
    end

    subgraph EdgeNetwork["Edge & Distribution"]
        CF["Cloudflare Pages Edge CDN\nServes compiled static HTML/JS/CSS\nConfig: _routes.json / SPA Fallback"]
    end

    subgraph IdentityEdge["Identity Provider"]
        FB["Firebase Authentication\nTokens: RS256 Signed JWTs\nEndpoints: identitytoolkit.googleapis.com"]
    end

    subgraph Compute["Render Compute Cloud"]
        BackendContainer["Docker Container: soho-suite-backend\nImage: eclipse-temurin:25-jre\nSpring Boot 4.1.1 (Java 25)\nStateless Web MVC / Port: ${PORT:8080}"]
    end

    subgraph Storage["Cloud Database"]
        PostgresContainer["PostgreSQL 16+ Database\nHost: Neon Serverless PostgreSQL\nPort: 5432 (SSL Mode: Require)\nSchemas: public (Flyway V1 - V12)"]
    end

    SPA -->|1. Fetch Assets: HTTPS GET| CF
    SPA -->|2. Authenticate: Email/Password| FB
    FB -->>|3. Return ID Token (JWT)| SPA
    SPA -->|4. API Requests: HTTPS + Authorization: Bearer JWT| BackendContainer
    BackendContainer -->|5. Cryptographic Key Verification| FB
    BackendContainer -->|6. JDBC / HikariCP Pool (TLS)| PostgresContainer
```

---

## Diagram 3: Component Diagram (C4 Level 3)

### Beginner Explanation
The Component diagram zooms into the Spring Boot backend server to show all the major building blocks (controllers, services, repositories) that make the application work. It shows how a request for sales analytics moves from the web controller into the analytics service, which queries the database repository and uses helper calculators to compute the final numbers.

### Technical Explanation
The C4 Level 3 diagram illustrates the internal decomposition of `backend/src/main/java/com/sohosuite/backend/`. Incoming HTTP requests are intercepted by `FirebaseBearerTokenFilter`, decoded via `FirebaseTokenVerifier`, and routed to specific `@RestController` classes. Business logic is executed in transactional `@Service` components, which coordinate across `@Repository` interfaces managing JPA entity persistence.

```mermaid
flowchart TD
    subgraph SecurityTier["Security & Filter Chain"]
        SecurityConfig["SecurityConfig.java\nCORS & Stateless Session"]
        BearerFilter["FirebaseBearerTokenFilter.java\nExtracts Bearer Token"]
        TokenVerifier["FirebaseTokenVerifier.java\nVerifies JWT with Firebase Admin"]
        SecurityContext["Spring SecurityContextHolder\nStores VerifiedFirebaseIdentity"]
    end

    subgraph Controllers["REST Controllers (/api/...)"]
        UserCtrl["UserController\n/api/users"]
        BizCtrl["BusinessController\n/api/businesses"]
        CollabCtrl["Invitation & Ownership Controllers\n/api/businesses/.../invitations"]
        DatasetCtrl["DatasetController\n/api/businesses/{id}/datasets"]
        AnalyticsCtrl["AnalyticsController\n/api/businesses/{id}/analytics"]
        InvCtrl["InventoryController\n/api/businesses/{id}/inventory"]
        ExpenseCtrl["ExpenseController\n/api/businesses/{id}/expenses"]
        ActivityCtrl["BusinessActivityController\n/api/businesses/{id}/activity"]
        ReportCtrl["ReportExportController\n/api/businesses/{id}/reports"]
    end

    subgraph Services["Domain Business Services"]
        UserService["UserService"]
        BizService["BusinessService"]
        CollabService["BusinessCollaborationService"]
        DatasetService["DatasetService\n+ DatasetFileParser (CSV/XLSX)"]
        AnalyticsService["AnalyticsService\n+ SalesMetricsCalculator\n+ HealthScoreCalculator"]
        InvService["InventoryService"]
        ExpenseService["ExpenseService"]
        ActivityService["BusinessActivityService"]
        ReportService["ReportExportService"]
    end

    subgraph Repositories["Data Persistence (Spring Data JPA)"]
        UserRepo["UserRepository"]
        BizRepo["BusinessRepository & MembershipRepository"]
        DatasetRepo["DatasetRepository & DatasetRowRepository"]
        AnalyticsRepo["DatasetAnalyticsConfigurationRepository"]
        InvRepo["InventoryItemRepository & MovementRepository"]
        ExpenseRepo["BusinessExpenseRepository"]
        ActivityRepo["BusinessActivityRepository"]
    end

    BearerFilter --> TokenVerifier
    TokenVerifier --> SecurityContext
    SecurityContext -.-> Controllers

    UserCtrl --> UserService
    BizCtrl --> BizService
    CollabCtrl --> CollabService
    DatasetCtrl --> DatasetService
    AnalyticsCtrl --> AnalyticsService
    InvCtrl --> InvService
    ExpenseCtrl --> ExpenseService
    ActivityCtrl --> ActivityService
    ReportCtrl --> ReportService

    UserService --> UserRepo
    BizService --> BizRepo
    DatasetService --> DatasetRepo
    DatasetService -.->|Logs Events| ActivityService
    AnalyticsService --> AnalyticsRepo
    AnalyticsService --> DatasetRepo
    AnalyticsService --> ExpenseRepo
    InvService --> InvRepo
    ExpenseService --> ExpenseRepo
    ActivityService --> ActivityRepo
```

---

## Diagram 4: High-Level Application Architecture (Layered View)

### Beginner Explanation
This diagram shows how Soho Suite separates responsibilities into four distinct horizontal layers: Presentation (what you see on screen), API & Routing (how requests are received), Business Logic (where business calculations happen), and Persistence (where data is safely stored in database tables).

### Technical Explanation
Soho Suite follows a classic four-tier enterprise architecture enforcing strict separation of concerns, defensive validation boundaries, and decoupled dependencies:

```mermaid
flowchart TD
    subgraph PresentationLayer["1. Presentation Tier (Frontend Client)"]
        UIViews["React 19 Pages & Shell\nOverview, Datasets, Analytics, Inventory, Expenses, Team, Activity"]
        UIState["React Contexts & State\nWorkspaceContext, AuthContext, seriesVisibility, navigation"]
        Transport["API Client & Transport\napiTransport.ts, apiClient.ts (Token Injection, Error Normalization)"]
    end

    subgraph ApiLayer["2. API & Security Tier (Spring Boot HTTP Entry)"]
        Cors["CORS Filter (sohosuite.security.cors.allowed-origins)"]
        AuthFilter["FirebaseBearerTokenFilter (Stateless JWT Verification)"]
        RestControllers["Spring MVC Controllers (@RestController, @Validated DTOs)"]
        GlobalErrors["GlobalExceptionHandler (@ControllerAdvice, RFC-7807 Error DTOs)"]
    end

    subgraph LogicLayer["3. Domain Business Logic Tier (Services & Calculators)"]
        CoreServices["Spring @Service Beans\nTransactional boundaries (@Transactional)"]
        DomainCalculators["Deterministic Functional Calculators\nSalesMetricsCalculator.java, HealthScoreCalculator.java"]
        FileParsers["Safe In-Memory File Parsers\nDatasetFileParser.java (Safe XML / UTF-8 CSV Stream)"]
        AuditLogging["BusinessActivityService (Immutable System Audit Trail)"]
    end

    subgraph PersistenceLayer["4. Persistence & Database Tier (Relational Storage)"]
        SpringData["Spring Data JPA Repositories (Hibernate ORM)"]
        FlywayMigrations["Flyway Migration Engine (Scripts V1 through V12)"]
        RelationalTables["PostgreSQL 16 Tables\nusers, business, business_membership, dataset, dataset_row, etc."]
    end

    PresentationLayer -->|JSON over HTTPS| ApiLayer
    ApiLayer --> LogicLayer
    LogicLayer --> PersistenceLayer
    AuditLogging -.->|Async/Sync Audit Writes| SpringData
```
