# Soho Suite — Complete Architecture, System Design & Technical Specification

> **Platform:** Soho Suite  
> **Repository:** `rahulrzn/soho-suite`  
> **Authors & Maintainers:** Soho Suite Engineering Team  
> **Target Deployment:** Render Web Service (Backend Docker Container) & Static Cloud Hosting (Frontend)  
> **Status:** Production-Ready & Pre-Deployment Audited  

---

## 1. Executive Summary & Platform Mission

### 1.1 What is Soho Suite?
**Soho Suite** is an affordable, modular, and privacy-conscious business management and self-service analytics platform designed specifically for small businesses, independent retailers, solopreneurs, and growing SMBs. 

Small business operators frequently struggle with fragmented data: sales receipts live in POS systems, expenses are in separate bank spreadsheets, inventory is tracked manually in Excel workbooks, and customer lists sit in notebooks or CSV exports. Soho Suite solves this fragmentation by providing an all-in-one workspace that consolidates operational data, detects data hygiene issues, models sales performance, tracks inventory and expenses, and calculates actionable business health indicators—all **without requiring SQL, data engineering skills, or expensive enterprise BI software**.

### 1.2 Core Capabilities
* **Workspace & Multi-Tenancy:** Isolated business workspaces with strict Role-Based Access Control (`OWNER`, `MANAGER`, `VIEWER`), invitations, and audit logging.
* **Dataset Ingestion Engine:** Resilient upload, validation, and schema detection for CSV and XLSX files up to 20,000 rows, with preview analysis and column confirmation.
* **Sales Analytics & Telemetry:** Dynamic revenue calculations, sales trend visualization, top-performing product detection, and period-over-period growth tracking.
* **Business Health Scoring:** Automated, weighted 5-factor scoring engine (profitability, revenue growth, cash flow, inventory turnover, and data freshness) with transparent mathematical formulas and factor limitations.
* **Operational Management:** Inventory catalog with stock movement tracking, reorder point alerts, and categorized expense tracking.
* **Export & Reporting:** Instant CSV and formatted financial snapshot reporting.

---

## 2. High-Level Architecture & Tech Stack

Soho Suite is built as a modern decoupled monorepo consisting of a high-performance React Single Page Application (SPA), a stateless Spring Boot REST API, a relational PostgreSQL database, and Firebase Authentication.

### 2.1 System Architecture Diagram

```mermaid
flowchart TD
    subgraph ClientLayer["Frontend Client (Browser / Mobile Web)"]
        UI["React 19 SPA (Vite + Tailwind CSS v4)"]
        Router["Client-Side Router (routes.ts)"]
        AuthContext["Firebase Auth Client SDK"]
        WorkspaceCtx["Workspace & Active Business Context"]
        ApiClient["Fetch API Client + Bearer Token Interceptor"]
    end

    subgraph AuthProvider["Identity Provider"]
        Firebase["Google Firebase Authentication\n- Email/Password & Google OAuth\n- JWT ID Token Generation\n- Email Verification Flow"]
    end

    subgraph BackendLayer["Spring Boot 4.1.1 Backend (Java 25)"]
        DockerEnv["Docker Container (Eclipse Temurin 25 JRE)"]
        SecurityFilter["FirebaseBearerTokenFilter\n(Stateless JWT Verifier)"]
        
        subgraph Controllers["REST Controllers"]
            UserController["UserController\n/api/users"]
            BizController["BusinessController\n/api/businesses"]
            DatasetController["DatasetController\n/api/businesses/{id}/datasets"]
            AnalyticsController["AnalyticsController\n/api/businesses/{id}/analytics"]
            InvController["InventoryController\n/api/businesses/{id}/inventory"]
            ExpenseController["ExpenseController\n/api/businesses/{id}/expenses"]
            CollabController["Invitation & Ownership Controllers"]
            ActivityController["BusinessActivityController\n/api/businesses/{id}/activity"]
        end

        subgraph BusinessServices["Domain Services"]
            DatasetService["DatasetService\n(CSV/XLSX Parser & Schema Validator)"]
            AnalyticsService["AnalyticsService\n(Sales & Health Metric Engines)"]
            InventoryService["InventoryService\n(Stock Levels & Concurrency Locks)"]
            ExpenseService["ExpenseService\n(Operating Outflows)"]
            ActivityService["BusinessActivityService\n(Audit Trail Logger)"]
        end

        JPARepos["Spring Data JPA Repositories (Hibernate)"]
    end

    subgraph DataLayer["Relational Database"]
        Flyway["Flyway Migration Engine (V1 - V12)"]
        Postgres[("PostgreSQL 16+\n- Workspace Multi-Tenant Tables\n- JSON Dataset Rows\n- Inventory & Transactions")]
    end

    %% Client Interactions
    UI --> Router
    Router --> WorkspaceCtx
    AuthContext -->|Obtains ID Token| Firebase
    AuthContext --> ApiClient
    ApiClient -->|HTTP Authorization: Bearer JWT| SecurityFilter

    %% Backend Flow
    SecurityFilter -->|Validate Token & Claims| Firebase
    SecurityFilter --> Controllers
    Controllers --> BusinessServices
    BusinessServices --> JPARepos
    JPARepos --> Postgres
    Flyway -.->|Applies Schemas on Boot| Postgres
```

### 2.2 Technology Stack Breakdown

| Layer | Component | Version | Role / Justification |
| :--- | :--- | :--- | :--- |
| **Frontend** | React | 19.2.8 | Latest React core with enhanced concurrent rendering and hooks. |
| | Vite | 8.3.0 | Next-generation fast frontend tooling and production bundler. |
| | TypeScript | 6.0.2 | End-to-end static type safety across API contracts and UI state. |
| | Tailwind CSS | 4.3.4 | Modern utility-first CSS framework for responsive dark-mode styling. |
| | Recharts | 2.15.4 | Declarative chart rendering for revenue trends and analytics telemetry. |
| | Lucide React | 0.575.0 | Consistent, lightweight vector iconography. |
| | Firebase Client | 13.2.0 | Client-side user authentication, session tokens, and password reset. |
| **Backend** | Java | 25 | Latest long-term cutting-edge OpenJDK with high-efficiency garbage collection. |
| | Spring Boot | 4.1.1 | Robust enterprise framework for REST APIs, dependency injection, and security. |
| | Spring Security | 4.1.1 | Stateless security filter chain enforcing Bearer token verification. |
| | Spring Data JPA | 4.1.1 | Repository pattern abstraction over relational PostgreSQL persistence. |
| | Flyway | 10.x | Schema versioning and reproducible database migrations (V1–V12). |
| | Firebase Admin | 9.11.0 | Server-side cryptographic verification of Firebase JWT tokens and claims. |
| | Lombok | 1.18.36 | Eliminates boilerplate boilerplate for getters, setters, and builders. |
| **Database** | PostgreSQL | 16+ | ACID-compliant relational storage with JSON array support for dataset rows. |
| **DevOps** | Docker | Multi-stage | Eclipse Temurin 25 JDK (Build) + Temurin 25 JRE (Runtime, 60% RAM cap). |
| | Render | Free Tier | Web Service deployment targeting 512MB RAM container limits. |

---

## 3. Authentication, Security & Tenant Isolation

### 3.1 Authentication & Authorization Flow

The application employs a stateless, token-based security architecture. The frontend negotiates user identity with Firebase Authentication. Upon each backend API invocation, the client provides a fresh Firebase ID token via the standard `Authorization: Bearer <TOKEN>` header.

```mermaid
sequenceDiagram
    autonumber
    actor User as Business Owner / User
    participant Frontend as React 19 Frontend
    participant Firebase as Firebase Auth Service
    participant Filter as FirebaseBearerTokenFilter
    participant Controller as Spring Boot API Controller
    participant Service as Business & Dataset Service
    participant DB as PostgreSQL Database

    User->>Frontend: Login with Email & Password
    Frontend->>Firebase: signInWithEmailAndPassword()
    Firebase-->>Frontend: UserCredential + ID Token (JWT)
    
    User->>Frontend: Navigate to Datasets / Analytics
    Frontend->>Firebase: user.getIdToken() (Fresh Token)
    Firebase-->>Frontend: Valid ID Token (JWT)
    
    Frontend->>Filter: GET /api/businesses/{id}/analytics\n[Authorization: Bearer <ID_TOKEN>]
    
    Filter->>Firebase: Cryptographically verify token signature & expiry
    Firebase-->>Filter: DecodedToken (UID, email, email_verified)
    
    alt Email Not Verified
        Filter-->>Frontend: 401 UNAUTHORIZED (Email verification required)
    else Token Invalid or Expired
        Filter-->>Frontend: 401 UNAUTHORIZED (Invalid Firebase token)
    else Valid & Verified
        Filter->>Filter: Instantiate VerifiedFirebaseIdentity & populate SecurityContext
        Filter->>Controller: Forward Request to Handler
        Controller->>Service: Execute getAnalytics(businessId)
        Service->>DB: Query Membership (business_id, user_uid)
        
        alt User not a member of businessId
            Service-->>Frontend: 403 FORBIDDEN (Access Denied)
        else User has OWNER/MANAGER/VIEWER role
            Service->>DB: Query datasets, sales, & expenses
            DB-->>Service: Return isolated business rows
            Service-->>Controller: Return AnalyticsOverviewDTO
            Controller-->>Frontend: 200 OK + Analytics JSON
            Frontend-->>User: Render KPI Cards & Visual Trends
        end
    end
```

### 3.2 Tenant Isolation & Role-Based Access Control (RBAC)

1. **Strict Scoping:** Every business resource (`dataset`, `inventory_item`, `business_expense`, `business_activity`) has a mandatory foreign key referencing `business.id`.
2. **Never Trust Browser Context:** The backend never trusts a client-supplied business ID or user ID. It extracts the authenticated user's `UID` from the verified token in `SecurityContextHolder` and checks the `business_membership` table.
3. **Role Hierarchy:**
   * **`OWNER`**: Full business authority. Can update business settings, delete datasets, trigger ownership transfers, invite/remove members, and manage finances. Exactly one owner exists per business (`V11__enforce_exactly_one_business_owner.sql`).
   * **`MANAGER`**: Operational authority. Can upload and confirm datasets, modify inventory, log expenses, and invite members. Cannot transfer ownership or delete the business.
   * **`VIEWER`**: Read-only access. Can inspect dashboards, view dataset summaries, read reports, and monitor inventory levels.
4. **Email Policy Enforcement:** `FirebaseEmailPolicy` mandates that all authenticated identities must possess a verified email address before performing business operations.

---

## 4. Database Architecture & Entity Relationships

The database schema is managed through 12 Flyway migrations (`V1` to `V12`), establishing an ACID-compliant schema with data integrity guarantees, foreign key cascades, and check constraints.

### 4.1 Complete Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    USERS ||--o{ BUSINESS_MEMBERSHIP : "participates in"
    BUSINESS ||--o{ BUSINESS_MEMBERSHIP : "has members"
    BUSINESS ||--o{ BUSINESS_LOCATION : "operates at"
    BUSINESS ||--o{ BUSINESS_TAX_REGISTRATION : "holds"
    BUSINESS ||--o{ DEPARTMENT : "organizes"
    BUSINESS ||--o{ DATASET : "owns"
    DATASET ||--o{ DATASET_ROW : "contains"
    BUSINESS ||--o{ DATASET_ANALYTICS_CONFIG : "configures"
    BUSINESS ||--o{ BUSINESS_EXPENSE : "records"
    BUSINESS ||--o{ INVENTORY_ITEM : "tracks"
    INVENTORY_ITEM ||--o{ INVENTORY_MOVEMENT : "logs"
    BUSINESS ||--o{ BUSINESS_ACTIVITY : "audits"
    BUSINESS ||--o{ BUSINESS_INVITATION : "issues"
    BUSINESS ||--o{ BUSINESS_OWNERSHIP_TRANSFER : "initiates"
    BUSINESS ||--o{ BUSINESS_HEALTH_INPUT : "configures"

    USERS {
        bigint id PK
        varchar firebase_uid UK
        varchar email UK
        varchar first_name
        varchar last_name
        varchar phone
        timestamp created_at
    }

    BUSINESS {
        bigint id PK
        varchar name
        varchar legal_name
        varchar slug UK
        varchar industry
        varchar currency
        varchar timezone
        timestamp created_at
    }

    BUSINESS_MEMBERSHIP {
        bigint id PK
        bigint business_id FK
        bigint user_id FK
        varchar role "OWNER, MANAGER, VIEWER"
        timestamp joined_at
    }

    DATASET {
        bigint id PK
        bigint business_id FK
        varchar name
        varchar original_filename
        varchar file_type "CSV, XLSX"
        varchar status "PENDING_REVIEW, IMPORTED, REJECTED"
        integer row_count
        integer column_count
        varchar idempotency_key
        varchar request_fingerprint
        jsonb columns_metadata
        jsonb findings
        timestamp created_at
        timestamp imported_at
    }

    DATASET_ROW {
        bigint id PK
        bigint dataset_id FK
        integer row_index
        text row_data "JSON Text Array of Cell Values"
    }

    DATASET_ANALYTICS_CONFIG {
        bigint id PK
        bigint business_id FK
        bigint dataset_id FK
        varchar date_column
        varchar sales_column
        varchar product_column
        varchar quantity_column
        timestamp updated_at
    }

    INVENTORY_ITEM {
        bigint id PK
        bigint business_id FK
        varchar sku
        varchar name
        numeric current_stock
        numeric reorder_level
        numeric unit_cost
        numeric unit_price
        varchar status "ACTIVE, INACTIVE, ARCHIVED"
    }

    INVENTORY_MOVEMENT {
        bigint id PK
        bigint inventory_item_id FK
        varchar movement_type "IN, OUT, ADJUSTMENT, SALE, RETURN"
        numeric quantity
        numeric balance_after
        varchar reference_id
        timestamp created_at
    }

    BUSINESS_EXPENSE {
        bigint id PK
        bigint business_id FK
        date expense_date
        numeric amount
        varchar currency
        varchar category
        varchar description
        timestamp created_at
    }

    BUSINESS_ACTIVITY {
        bigint id PK
        bigint business_id FK
        varchar actor_firebase_uid
        varchar action
        varchar entity_type
        varchar entity_id
        text details
        timestamp occurred_at
    }

    BUSINESS_INVITATION {
        bigint id PK
        bigint business_id FK
        varchar email
        varchar role
        varchar token UK
        varchar status "PENDING, ACCEPTED, EXPIRED, CANCELLED"
        timestamp expires_at
    }

    BUSINESS_OWNERSHIP_TRANSFER {
        bigint id PK
        bigint business_id FK
        bigint target_user_id FK
        varchar transfer_token UK
        varchar status "PENDING, COMPLETED, CANCELLED"
        timestamp expires_at
    }

    BUSINESS_HEALTH_INPUT {
        bigint id PK
        bigint business_id FK
        numeric target_margin_percent
        numeric cash_reserve_amount
        numeric monthly_fixed_burn
        timestamp updated_at
    }
```

### 4.2 Migration Chronology
* **V1:** Initial relational schema (`users`, `business`, `location`, `tax_registration`, `department`).
* **V2:** Relaxed legacy user column constraints to support Firebase federated sign-in.
* **V3:** Expanded business profile attributes (currency, timezone, slug).
* **V4:** Case-insensitive email uniqueness enforcement via lowercase indices.
* **V5:** Introduced dataset ingestion (`dataset`, `dataset_row`) with state tracking and row indexing.
* **V6:** Added multi-user business memberships and role assignments.
* **V7:** Request fingerprinting for cryptographic idempotency validation on uploads.
* **V8:** Dataset analytics column configuration (`dataset_analytics_config`) for dynamic mapping.
* **V9:** MVP operational tracking (`inventory_item`, `inventory_movement`, `business_expense`, `business_activity`, invitations, and transfers).
* **V10–V11:** Database-level trigger and index enforcing exactly one active `OWNER` per business.
* **V12:** Health score calibration inputs (`business_health_input`).

---

## 5. Core Engine & Data Pipelines

### 5.1 Dataset Ingestion & Schema Detection Pipeline

The dataset ingestion pipeline is designed for safety, resilience, and user control. It never blindly injects raw data into operational tables.

```mermaid
flowchart TD
    Start["User Selects CSV or XLSX File"] --> Upload["POST /api/businesses/{id}/datasets\nHeader: Idempotency-Key\nMultipart: file, name, description"]
    
    Upload --> IdempCheck{"Check Idempotency-Key"}
    IdempCheck -->|Existing Key + Same File| ReturnExisting["Return Staged Preview (200 OK)"]
    IdempCheck -->|Existing Key + Different File| ConflictErr["409 IDEMPOTENCY_CONFLICT"]
    IdempCheck -->|New Key| ValLimits{"Validate File Constraints"}
    
    ValLimits -->|Size > 5MB or Rows > 20,000| RejectErr["400 BAD_REQUEST (Limit Exceeded)"]
    ValLimits -->|Safe| SafeParse["Stream Parser\n- CSV: Java UTF-8 Reader\n- XLSX: Secure XML/ZIP (No External DTD/Entities)"]
    
    SafeParse --> SchemaDetect["Schema & Quality Inspection:\n- Identify blank or duplicate headers\n- Count null/empty cells per column\n- Infer data types (TEXT, NUMBER, DATE)\n- Check for duplicate rows"]
    
    SchemaDetect --> StageDB["Persist in public.dataset\n- Status: PENDING_REVIEW\n- Store findings & column metadata\n- Store first 100 rows in dataset_row"]
    
    StageDB --> UIReview["UI Presents 'Needs Review' Screen:\n- Displays 20-row preview\n- Highlights data anomalies & type guesses\n- Allows column renaming"]
    
    UIReview --> ConfirmAction["User Clicks 'Review Schema & Confirm Import'\nPOST /datasets/{id}/confirm\nBody: { columnNames: [...] }"]
    
    ConfirmAction --> ValidateSchema{"Validate Column Names\n- Non-empty\n- Unique"}
    ValidateSchema -->|Duplicate/Empty| FixSchema["Return 400 Validation Error"]
    ValidateSchema -->|Valid| Finalize["Update Status to IMPORTED\nLog Activity Event\nUnlock for Analytics Telemetry"]
```

### 5.2 Business Health Score Algorithm

The health score calculation (`HealthScoreCalculator.java`) provides small business owners with a holistic, directional operational rating between 0 and 100 based on five core dimensions:

$$\text{Health Score} = \frac{1}{|A|} \sum_{i \in A} \text{Component Score}_i \quad \text{where } |A| \ge 3$$

| Dimension | Measured Metric | Mathematical Formula | Target / Benchmark |
| :--- | :--- | :--- | :--- |
| **1. Profitability** | Operating Margin | $\text{clamp}\left(\frac{\text{Margin } \%}{55} \times 100, 0, 100\right)$ | Benchmark target: 55% operating margin |
| **2. Revenue Growth** | Period Sales Change | $\text{clamp}\left(50 + \text{SalesChange } \%, 0, 100\right)$ | Baseline 50 at 0% change; scales with growth |
| **3. Cash Flow** | Cash Runway | Modeled from cash inputs vs monthly burn | Requires recorded reserve & expense burn |
| **4. Inventory Turnover**| Velocity of Stock | $\frac{\text{Cost of Goods Sold}}{\text{Average Inventory Value}}$ | Evaluates stock capital efficiency |
| **5. Data Freshness** | Dataset Recency | $\text{clamp}\left(100 - \text{DatasetAgeDays}, 0, 100\right)$ | 100-day freshness degradation scale |

> **Data Integrity Gating:** If fewer than 3 factors are computable due to missing source data (e.g., no expenses logged), the system outputs `INSUFFICIENT_DATA` rather than generating an inaccurate or misleading score.

---

## 6. Frontend Architecture & Design System

The frontend is built using **React 19**, **Vite**, and **Tailwind CSS v4**, structured around an ergonomic component hierarchy and a deterministic client-side routing model.

### 6.1 Routing Architecture (`frontend/src/app/routes.ts`)
The application uses a lightweight, hash-free, declarative routing engine with zero bloated external router dependencies:
* `/overview`: Executive KPI dashboard and high-level charts.
* `/datasets`: Dataset library, file dropzone, upload progress, and format status.
* `/datasets/:id`: Deep-dive schema review, column mapper, data preview, and confirmation.
* `/analytics`: In-depth telemetry, sales trends, volume analysis, and health scoring.
* `/inventory`: Product catalog, current stock, reorder levels, and movement history.
* `/expenses`: Operating expense ledger, spend breakdown, and category charts.
* `/reports`: Exportable financial snapshots and CSV downloads.
* `/team`: Member list, role assignment, invite generation, and ownership handover.
* `/activity`: Immutable audit trail showing system-wide operational events.
* `/settings/business`: Workspace profile, legal name, currency, and timezone.
* `/settings/profile`: User account details and Firebase profile management.
* `/tools/integration`: Live developer workbench for exercising backend REST endpoints.

### 6.2 State Management & Network Strategy
1. **Workspace Context:** Tracks the active business organization, user memberships, and global reload triggers.
2. **On-Demand Token Injection:** API calls via `frontend/src/api/` automatically invoke `auth.currentUser.getIdToken()` to ensure expired tokens are never transmitted.
3. **Idempotent Network Calls:** Sensitive write operations (such as dataset uploads) attach a client-generated UUID in the `Idempotency-Key` header, guaranteeing that accidental double-submits or flaky network retries do not duplicate state.

---

## 7. DevOps, Docker & Containerization

### 7.1 Production Multi-Stage Dockerfile (`backend/Dockerfile`)

The backend container is engineered for strict production deployment on Render's Web Service (Free Tier) adhering to a 512 MB memory boundary.

```mermaid
flowchart LR
    subgraph BuildStage["Stage 1: Builder (eclipse-temurin:25-jdk)"]
        MvnConfig["1. Copy .mvn/, mvnw, pom.xml"]
        Prefetch["2. ./mvnw dependency:go-offline -B"]
        Source["3. Copy src/"]
        Package["4. ./mvnw clean package -DskipTests -B"]
        Validate["5. Validate exactly 1 JAR generated\n& stage to /build/app.jar"]
    end

    subgraph RuntimeStage["Stage 2: Runtime (eclipse-temurin:25-jre)"]
        User["1. Create unprivileged 'soho' user & group"]
        CopyJar["2. COPY --from=builder /build/app.jar"]
        EnvPort["3. Set ENV PORT=8080 & EXPOSE 8080"]
        Entry["4. ENTRYPOINT: java\n-XX:+UseContainerSupport\n-XX:MaxRAMPercentage=60.0\n-XX:+ExitOnOutOfMemoryError\n-jar /app/app.jar"]
    end

    BuildStage -->|Copies only optimized JAR| RuntimeStage
```

### 7.2 Memory Sizing & JVM Ergonomics for 512MB RAM
* **`-XX:+UseContainerSupport`**: Informs the OpenJDK runtime to respect Linux cgroup memory constraints rather than physical host RAM.
* **`-XX:MaxRAMPercentage=60.0`**: Allocates **~307.2 MB** of the 512 MB container limit to the Java Heap.
* **Native Buffer Headroom (~204.8 MB)**: Reserved for Metaspace (classes), thread stacks (1MB per OS thread), Garbage Collector bookkeeping, and JVM internal buffers, preventing Linux Out-Of-Memory (OOM) killer terminations.
* **`-XX:+ExitOnOutOfMemoryError`**: Immediately terminates the container upon an OOM condition, allowing Render's orchestrator to restart a clean instance instead of hanging in a degraded state.
* **Dynamic Port Binding**: Honors `${PORT:8080}` passed dynamically by Render's routing proxy.

---

## 8. Summary of API Endpoints

| Category | Method | Path | Role / Purpose |
| :--- | :--- | :--- | :--- |
| **Authentication** | `GET` | `/api/users/me` | Fetch active user profile from database. |
| | `PUT` | `/api/users/me` | Update name and phone number. |
| **Business** | `GET` | `/api/businesses` | List all businesses accessible to caller. |
| | `POST` | `/api/businesses` | Create a new business and assign caller as `OWNER`. |
| | `GET` | `/api/businesses/{id}` | Retrieve business details, currency, and timezone. |
| | `PUT` | `/api/businesses/{id}` | Update business profile (Owner/Manager). |
| **Datasets** | `GET` | `/api/businesses/{id}/datasets` | List all datasets and review statuses. |
| | `POST` | `/api/businesses/{id}/datasets` | Multipart upload (CSV/XLSX) with `Idempotency-Key`. |
| | `GET` | `/api/businesses/{id}/datasets/{datasetId}` | Detailed findings, column schema, and 20 preview rows. |
| | `POST` | `/api/businesses/{id}/datasets/{datasetId}/confirm` | Confirm reviewed schema and transition to `IMPORTED`. |
| | `GET` | `/api/businesses/{id}/datasets/{datasetId}/rows` | Bounded pagination of stored rows (1–100 per page). |
| **Analytics** | `GET` | `/api/businesses/{id}/analytics/overview` | Core revenue, volume, and period growth KPIs. |
| | `GET` | `/api/businesses/{id}/analytics/health-score` | 5-factor weighted business health score assessment. |
| | `PUT` | `/api/businesses/{id}/analytics/config` | Map dataset columns (date, sales, quantity). |
| **Inventory** | `GET` | `/api/businesses/{id}/inventory` | List stock items, SKUs, and reorder alerts. |
| | `POST` | `/api/businesses/{id}/inventory` | Create new catalog item. |
| | `POST` | `/api/businesses/{id}/inventory/{itemId}/movement` | Record stock in/out/adjustment with balance update. |
| **Expenses** | `GET` | `/api/businesses/{id}/expenses` | List logged expenses and category breakdowns. |
| | `POST` | `/api/businesses/{id}/expenses` | Log operational expense transaction. |
| **Collaboration** | `POST` | `/api/businesses/{id}/invitations` | Issue team member invitation email/token. |
| | `POST` | `/api/businesses/invitations/accept` | Accept pending workspace membership. |
| | `POST` | `/api/businesses/{id}/ownership-transfer` | Initiate 2-step ownership transfer handshake. |
| | `POST` | `/api/businesses/ownership-transfer/accept` | Complete transfer and promote target user to `OWNER`. |
| **Activity** | `GET` | `/api/businesses/{id}/activity` | Fetch chronological audit log of business actions. |
| **Reports** | `GET` | `/api/businesses/{id}/reports/summary` | Generate aggregated business report data for export. |

---

## 9. Verification & Quality Assurance

* **Backend Test Suite:** 124 tests passing across integration, security filters, data persistence, and concurrency locks (`mvnw test`).
* **Frontend Test Suite:** 52 Vitest unit and integration tests passing (`npm test`).
* **Compiler & Type Safety:** 0 TypeScript compiler warnings or errors (`tsc -b`).
* **Database Migration Status:** All 12 Flyway migrations verified against real PostgreSQL instances via Testcontainers.
