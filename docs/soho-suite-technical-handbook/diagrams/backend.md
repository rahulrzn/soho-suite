# Soho Suite — Backend Architecture Diagrams

> **Handbook Section:** Diagrams / Backend  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Layers:** Spring Boot 4.1.1, Java 25, Security Filter Chain, Controllers, Services, Repositories  

This document contains architectural diagrams depicting the internal design, request processing pipelines, module interactions, and error-handling mechanisms of the Soho Suite Spring Boot backend.

---

## Diagram 10: Backend Package & Module Dependency Diagram

### Beginner Explanation
The backend is organized into neat folders called "packages". Each package is responsible for a specific business feature: users, businesses, datasets, analytics, inventory, expenses, collaboration, activity, and security. This diagram shows which folders talk to each other and proves that the code isn't a tangled mess of spaghetti.

### Technical Explanation
The Spring Boot application located in `backend/src/main/java/com/sohosuite/backend/` is designed as a **modular monolith**. The diagram illustrates compile-time and runtime package dependencies. Business logic packages depend on shared infrastructure (`config`, `security`, `exception`) and cross-domain events (e.g. `dataset`, `inventory`, and `expense` trigger audit events in `activity`), while preventing circular package dependencies.

```mermaid
flowchart TD
    subgraph CoreInfra["Core Infrastructure & Cross-Cutting"]
        Config["com.sohosuite.backend.config\n- SecurityConfig\n- FirebaseConfig"]
        Security["com.sohosuite.backend.security\n- FirebaseBearerTokenFilter\n- FirebaseTokenVerifier\n- FirebaseEmailPolicy"]
        Exception["com.sohosuite.backend.exception\n- GlobalExceptionHandler\n- Domain Exceptions"]
    end

    subgraph IdentityDomain["Identity & Tenancy Modules"]
        User["com.sohosuite.backend.user\n- User Entity & Service\n- Profile Endpoints"]
        Business["com.sohosuite.backend.business\n- Business, Location, Membership\n- Multi-Tenant Authority"]
        Collab["com.sohosuite.backend.collaboration\n- Invitations & Handshakes\n- Ownership Transfers"]
    end

    subgraph DataDomain["Data & Analytics Modules"]
        Dataset["com.sohosuite.backend.dataset\n- Dataset & DatasetRow\n- DatasetFileParser (CSV/XLSX)"]
        Analytics["com.sohosuite.backend.analytics\n- AnalyticsService\n- Sales & Health Calculators"]
        Report["com.sohosuite.backend.report\n- ReportExportService\n- CSV / Financial Summaries"]
    end

    subgraph OperationsDomain["Operational Modules"]
        Inventory["com.sohosuite.backend.inventory\n- Item & Movement\n- Stock Reorder Rules"]
        Expense["com.sohosuite.backend.expense\n- BusinessExpense\n- Categorization & Ledger"]
        Activity["com.sohosuite.backend.activity\n- BusinessActivityEvent\n- Immutable Audit Logging"]
    end

    Security --> User
    User --> Business
    Business --> Collab
    
    Dataset --> Business
    Dataset --> Activity
    
    Analytics --> Business
    Analytics --> Dataset
    Analytics --> Expense
    
    Inventory --> Business
    Inventory --> Activity
    
    Expense --> Business
    Expense --> Activity
    
    Collab --> Business
    Collab --> Activity
    
    Report --> Analytics
    Report --> Inventory
    Report --> Expense
```

---

## Diagram 11: Spring Boot Request Lifecycle

### Beginner Explanation
When an HTTP request arrives at our backend server from the internet, it doesn't jump directly into the database. It goes through a strict security gauntlet:
1. First, CORS checks if the website making the request is allowed.
2. Next, the security filter validates the Firebase digital badge (token).
3. Then, the controller unpacks and checks the inputs.
4. Next, the business service ensures you actually belong to that business.
5. Finally, the database query runs and the answer is sent back as JSON.

### Technical Explanation
This detailed sequence traces the exact execution flow of an HTTP request through Spring Security's `SecurityFilterChain`, the custom `FirebaseBearerTokenFilter`, Spring MVC dispatcher servlet, business transaction boundaries (`@Transactional`), Hibernate JPA persistence, and out to the HTTP response:

```mermaid
sequenceDiagram
    autonumber
    actor Client as Frontend Client
    participant CORS as CorsFilter (Spring Security)
    participant AuthFilter as FirebaseBearerTokenFilter
    participant Verifier as FirebaseTokenVerifier
    participant SecCtx as SecurityContextHolder
    participant Dispatcher as DispatcherServlet
    participant Controller as BusinessController (@RestController)
    participant Service as BusinessService (@Service @Transactional)
    participant Repo as BusinessRepository (Spring Data JPA)
    participant DB as PostgreSQL (Neon DB)

    Client->>CORS: HTTP Request (Method, Headers, Bearer Token)
    
    alt Preflight Request (OPTIONS)
        CORS-->>Client: 200 OK (Allowed Origins, Methods, Headers)
    else Actual Request (GET/POST/PUT/DELETE)
        CORS->>AuthFilter: Passes CORS validation
        AuthFilter->>AuthFilter: Extract 'Authorization: Bearer <TOKEN>'
        
        alt Missing or Malformed Token
            AuthFilter-->>Client: 401 UNAUTHORIZED {"code": "UNAUTHORIZED", "message": "..."}
        else Token Present
            AuthFilter->>Verifier: verifyToken(bearerToken)
            Verifier->>Verifier: Check signature against Google public certs
            
            alt Invalid Signature or Expired
                Verifier-->>AuthFilter: Throws InvalidFirebaseTokenException
                AuthFilter-->>Client: 401 UNAUTHORIZED
            else Token Valid & Email Verified
                Verifier-->>AuthFilter: Returns VerifiedFirebaseIdentity(uid, email)
                AuthFilter->>SecCtx: Set Authentication in SecurityContext
                AuthFilter->>Dispatcher: Chain.doFilter(request, response)
                
                Dispatcher->>Controller: Route to matching @RequestMapping method
                Controller->>Controller: Validate @Valid DTO parameters
                Controller->>Service: Invoke service method
                
                Service->>Service: Check business membership & role permissions
                alt Caller not authorized for this businessId
                    Service-->>Client: 403 FORBIDDEN (BusinessAccessDeniedException)
                else Authorized
                    Service->>Repo: Execute SQL query / entity mutation
                    Repo->>DB: Send prepared statement over JDBC
                    DB-->>Repo: Return result set
                    Repo-->>Service: Return entity / projections
                    Service-->>Controller: Return response DTO
                    Controller-->>Client: 200 OK (or 201 Created) with JSON payload
                end
            end
        end
    end
```

---

## Diagram 12: Backend Layered Architecture Diagram

### Beginner Explanation
Soho Suite is built like a secure bank. The security guard at the door (Security Layer) verifies your ID. The teller at the counter (Controller Layer) takes your request and checks your paperwork. The back-office manager (Service Layer) verifies your account rules and calculates interest. Finally, the locked vault (Repository & Database Layer) retrieves the cash or updates the ledger.

### Technical Explanation
The backend enforces clean separation between HTTP transport, domain computation, and relational persistence. Data Transfer Objects (DTOs) decouple external API contracts from internal JPA entities, preventing accidental schema leakage or mass-assignment vulnerabilities.

```mermaid
flowchart TD
    subgraph Layer1["1. Web & Security Layer"]
        SecurityConfig["SecurityConfig.java (Stateless WebMvc Security)"]
        BearerFilter["FirebaseBearerTokenFilter.java (JWT Extraction)"]
        RestControllers["@RestController Classes (e.g. AnalyticsController.java)\n- Path parameter extraction\n- Request DTO validation (@Valid, @NotNull)\n- HTTP status mapping (200, 201, 204)"]
        ExceptionAdvisor["GlobalExceptionHandler.java (@ControllerAdvice)\n- Catches domain exceptions and maps to RFC-7807 responses"]
    end

    subgraph Layer2["2. Application & Domain Service Layer"]
        Services["@Service Classes (e.g. AnalyticsService.java)\n- Transaction boundaries (@Transactional)\n- Business authorization & role enforcement\n- Orchestration across multiple repositories"]
        Calculators["Domain Calculators\n- HealthScoreCalculator.java (Weighted 5-factor scoring)\n- SalesMetricsCalculator.java (Period aggregations)\n- DatasetFileParser.java (Safe XML & CSV streams)"]
    end

    subgraph Layer3["3. Data Persistence Layer"]
        JPARepos["Spring Data JPA Repositories (e.g. DatasetRepository.java)\n- Derived query methods\n- Native queries with business_id scoping\n- Optimistic locking & idempotency keys"]
        Entities["JPA Entities (@Entity, e.g. Dataset.java, DatasetRow.java)\n- Relational table mappings\n- Foreign key constraints"]
    end

    subgraph Layer4["4. Database Tier"]
        Postgres["PostgreSQL Database Engine\n- Relational tables, unique constraints, and B-Tree indexes"]
    end

    Layer1 -->|Validated DTOs| Layer2
    Layer2 -->|Entities & Queries| Layer3
    Layer3 -->|SQL / JDBC| Layer4
```

---

## Diagram 13: Module Interaction Diagram

### Beginner Explanation
This diagram shows how different features in Soho Suite help each other. For example, when you calculate your Business Health Score, the Analytics module doesn't work in isolation—it reaches out to the Dataset module to check sales, the Expense module to check your costs, and the Business module to check your currency.

### Technical Explanation
This diagram documents the explicit service-to-service interactions across business domains. Domain services maintain high cohesion and communicate via explicit method calls within the Spring application context:

```mermaid
flowchart LR
    subgraph Tenancy["Tenancy & Identity"]
        BizService["BusinessService\n(Workspace Lifecycle)"]
        CollabService["BusinessCollaborationService\n(Invites & Transfers)"]
    end

    subgraph Operations["Operational Engines"]
        DatasetService["DatasetService\n(Ingestion & Staging)"]
        InventoryService["InventoryService\n(Catalog & Stock Balances)"]
        ExpenseService["ExpenseService\n(Operating Outflows)"]
    end

    subgraph AnalyticsEngine["Analytics & Insights"]
        AnalyticsService["AnalyticsService\n(Sales & Health Scoring)"]
        ReportService["ReportExportService\n(Financial Aggregations)"]
    end

    subgraph Audit["Compliance & Governance"]
        ActivityService["BusinessActivityService\n(Append-Only Audit Log)"]
    end

    CollabService -->|Validates Membership| BizService
    CollabService -->|Records Invitation Events| ActivityService
    
    DatasetService -->|Checks Tenant Role| BizService
    DatasetService -->|Records Import Audit| ActivityService
    
    InventoryService -->|Checks Tenant Role| BizService
    InventoryService -->|Records Stock Adjustments| ActivityService
    
    ExpenseService -->|Checks Tenant Role| BizService
    ExpenseService -->|Records Expense Creation| ActivityService
    
    AnalyticsService -->|Fetches Confirmed Sales Rows| DatasetService
    AnalyticsService -->|Fetches Operating Outflows| ExpenseService
    AnalyticsService -->|Validates Workspace Currency| BizService
    
    ReportService -->|Pulls Aggregated Sales| AnalyticsService
    ReportService -->|Pulls Stock Valuation| InventoryService
    ReportService -->|Pulls Categorized Expenses| ExpenseService
```

---

## Diagram 14: API Request/Response Sequence Diagram (Generic Pattern)

### Beginner Explanation
Here is the step-by-step conversation between your browser and our server whenever you perform an action (like adding a new product to inventory). It shows how data travels back and forth, from typing in the form to saving it in PostgreSQL.

### Technical Explanation
This sequence diagram illustrates the lifecycle of a typical mutative REST request (`POST /api/businesses/{id}/inventory`):

```mermaid
sequenceDiagram
    autonumber
    actor User as Client Application
    participant Ctrl as InventoryController
    participant Serv as InventoryService
    participant Repo as InventoryItemRepository
    participant Audit as BusinessActivityService
    participant DB as PostgreSQL

    User->>Ctrl: POST /api/businesses/10/inventory\n{ "sku": "WIDGET-01", "name": "Standard Widget", "unitCost": 12.50 }\n[Authorization: Bearer <TOKEN>]
    
    Ctrl->>Ctrl: Validate Request (@Valid @NotNull annotations)
    Ctrl->>Serv: createItem(businessId: 10, request)
    
    Serv->>Serv: verifyCallerIsMember(businessId: 10, requiredRoles: [OWNER, MANAGER])
    Serv->>Repo: existsByBusinessIdAndSku(10, "WIDGET-01")
    Repo->>DB: SELECT 1 FROM inventory_item WHERE business_id = 10 AND sku = 'WIDGET-01'
    DB-->>Repo: false (No conflict)
    
    Serv->>Repo: save(new InventoryItem(businessId, sku, name, unitCost))
    Repo->>DB: INSERT INTO inventory_item (...) VALUES (...) RETURNING id
    DB-->>Repo: Stored InventoryItem entity (id = 42)
    
    Serv->>Audit: recordEvent(10, "INVENTORY_CREATED", "inventory_item", "42")
    Audit->>DB: INSERT INTO business_activity (...) VALUES (...)
    
    Serv-->>Ctrl: InventoryItemResponse DTO
    Ctrl-->>User: 201 Created\n{ "id": 42, "sku": "WIDGET-01", "name": "Standard Widget", "unitCost": 12.50 }
```

---

## Diagram 15: Error-Handling and Validation Flow

### Beginner Explanation
What happens when things go wrong? If you type a negative number for stock, forget to fill out a required field, or try to edit a business you don't belong to, the application doesn't crash. It catches the problem immediately, figures out exactly what went wrong, and sends back a helpful, human-readable error explanation.

### Technical Explanation
Error handling is centralized in `backend/src/main/java/com/sohosuite/backend/exception/GlobalExceptionHandler.java`. Any uncaught domain exception, validation failure, or authorization error is intercepted and transformed into a standardized JSON response matching RFC-7807 problem details:

```mermaid
flowchart TD
    Req["Incoming API Request"] --> Execution["Controller / Service Execution"]
    
    Execution --> Outcome{"Execution Outcome"}
    Outcome -->|Success| Return200["200 OK / 201 Created (JSON Response)"]
    
    Outcome -->|MethodArgumentNotValidException| HandleVal["GlobalExceptionHandler.handleValidationErrors()"]
    HandleVal --> Resp400["400 BAD_REQUEST\n{\n  'code': 'VALIDATION_ERROR',\n  'message': 'Invalid input parameters',\n  'errors': { 'unitCost': 'must be greater than 0' }\n}"]
    
    Outcome -->|BusinessAccessDeniedException| Handle403["GlobalExceptionHandler.handleAccessDenied()"]
    Handle403 --> Resp403["403 FORBIDDEN\n{\n  'code': 'ACCESS_DENIED',\n  'message': 'You do not have permission for this business workspace'\n}"]
    
    Outcome -->|BusinessNotFoundException| Handle404["GlobalExceptionHandler.handleNotFound()"]
    Handle404 --> Resp404["404 NOT_FOUND\n{\n  'code': 'NOT_FOUND',\n  'message': 'Requested business entity does not exist'\n}"]
    
    Outcome -->|DatasetIdempotencyConflictException| Handle409["GlobalExceptionHandler.handleConflict()"]
    Handle409 --> Resp409["409 CONFLICT\n{\n  'code': 'IDEMPOTENCY_CONFLICT',\n  'message': 'Idempotency key was already used with different upload content'\n}"]
    
    Outcome -->|Unhandled Exception / DB Error| Handle500["GlobalExceptionHandler.handleGeneral()"]
    Handle500 --> LogAlert["Log Stack Trace at ERROR Level (Masking Secrets)"]
    LogAlert --> Resp500["500 INTERNAL_SERVER_ERROR\n{\n  'code': 'INTERNAL_ERROR',\n  'message': 'An unexpected server error occurred'\n}"]
```
