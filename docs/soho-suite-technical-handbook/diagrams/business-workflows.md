# Soho Suite — Business Workflow Diagrams

> **Handbook Section:** Diagrams / Business Workflows  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Features:** Authentication, Workspace Onboarding, Dataset Staging, Analytics, Inventory, Expenses, Collaboration  

This document contains step-by-step workflow diagrams for all business processes implemented across Soho Suite.

---

## Diagram 25: User Registration and Login Workflow

### Beginner Explanation
How does a new business owner sign up? They fill out their name, email, and password. Google Firebase registers their account and sends a verification email. The owner clicks the link in their inbox to verify their identity, and then signs in. The backend creates a user profile and welcomes them to the workspace.

### Technical Explanation
The sequence involves client-side Firebase user creation (`createUserWithEmailAndPassword`), email verification dispatch (`sendEmailVerification`), backend profile synchronization via `POST /api/users/me`, and email-verification policy gating:

```mermaid
sequenceDiagram
    autonumber
    actor User as New Business Owner
    participant Frontend as React SPA (AuthForm.tsx)
    participant Firebase as Google Firebase Auth
    participant Backend as Spring Boot API (UserController)
    participant DB as PostgreSQL (public.users)

    User->>Frontend: Fills Name, Email, Password, clicks "Create Account"
    Frontend->>Firebase: createUserWithEmailAndPassword(auth, email, password)
    Firebase-->>Frontend: UserCredential (uid, email, emailVerified: false)
    
    Frontend->>Firebase: sendEmailVerification(user)
    Firebase-->>User: Verification Email with Action Link
    Frontend->>User: Displays "Check your inbox and verify your email"
    
    User->>User: Clicks verification link in email inbox
    Firebase->>Firebase: Marks user record emailVerified = true
    
    User->>Frontend: Enters email and password to log in
    Frontend->>Firebase: signInWithEmailAndPassword(auth, email, password)
    Firebase-->>Frontend: Active Session (emailVerified: true) + Bearer ID Token
    
    Frontend->>Backend: GET /api/users/me (Bearer Token)
    alt User profile does not exist yet
        Backend->>DB: INSERT INTO public.users (firebase_uid, email, created_at)
        DB-->>Backend: Created User Record
    end
    Backend-->>Frontend: 200 OK (UserProfileResponse)
    Frontend->>User: Redirects to Workspace Shell
```

---

## Diagram 26: Business/Workspace Creation & Onboarding Workflow

### Beginner Explanation
When a user signs in for the first time, they don't have a business yet. Soho Suite presents an onboarding screen asking for their business name, legal name, currency (like USD or INR), and timezone. Once submitted, Soho Suite creates their business workspace and automatically crowns them as the business Owner.

### Technical Explanation
The workspace provisioning flow is managed through `BusinessController.java` (`POST /api/businesses`) and `BusinessService.java`, executing within a database transaction to create both the `public.business` record and the initial `OWNER` membership in `public.business_membership`:

```mermaid
sequenceDiagram
    autonumber
    actor Owner as Authenticated User
    participant Frontend as WorkspacePage.tsx
    participant Controller as BusinessController
    participant Service as BusinessService
    participant Repo as BusinessRepository & MembershipRepository
    participant DB as PostgreSQL

    Owner->>Frontend: Enters "Acme Coffee", currency "USD", timezone "America/New_York"
    Frontend->>Controller: POST /api/businesses\n{\n  "name": "Acme Coffee",\n  "currency": "USD",\n  "timezone": "America/New_York"\n}\nHeader: Authorization: Bearer <TOKEN>
    
    Controller->>Service: createBusiness(request, verifiedIdentity)
    
    rect rgb(20, 25, 35)
        Note over Service,DB: Transaction Boundary (@Transactional)
        Service->>Repo: Generate unique URL slug (e.g. "acme-coffee")
        Service->>Repo: save(new Business("Acme Coffee", slug, "USD", "America/New_York"))
        Repo->>DB: INSERT INTO public.business (...) RETURNING id (e.g. id = 10)
        
        Service->>Repo: save(new BusinessMembership(businessId: 10, userId, role: OWNER))
        Repo->>DB: INSERT INTO public.business_membership (business_id, user_id, role) VALUES (10, 1, 'OWNER')
    end
    
    Service-->>Controller: BusinessResponse DTO
    Controller-->>Frontend: 201 Created\n{ "id": 10, "name": "Acme Coffee", "slug": "acme-coffee", "role": "OWNER" }
    Frontend->>Frontend: Set active business ID in WorkspaceContext
    Frontend->>Owner: Renders Dashboard with fresh empty state
```

---

## Diagram 27: Dataset Upload, Validation & Staging Workflow

### Beginner Explanation
Small business owners have sales spreadsheets from their cash registers or POS systems. When they upload a CSV or Excel file, Soho Suite doesn't immediately mix it into the live database. Instead, it inspects the file, checks for errors (like missing columns or duplicate rows), generates a 20-row preview, and places it in "Needs Review" status so the owner can verify the data.

### Technical Explanation
The upload pipeline leverages `DatasetController.java` (`POST /api/businesses/{id}/datasets`), `DatasetService.java`, and `DatasetFileParser.java`. It validates idempotency, file size, row limits, and streams rows into `public.dataset_row` as JSON arrays without retaining binary files:

```mermaid
flowchart TD
    Start["User Selects CSV or XLSX File (Drag & Drop)"] --> GenKey["Frontend Generates UUID (Idempotency-Key)"]
    GenKey --> SendReq["POST /api/businesses/{id}/datasets\nHeader: Idempotency-Key\nMultipart: file, name, description"]
    
    SendReq --> IdempCheck{"Check (business_id, idempotency_key)\nin public.dataset"}
    IdempCheck -->|Found with Same SHA-256 Hash| ReturnStaged["Return 200 OK (Existing Staged Dataset Preview)"]
    IdempCheck -->|Found with Different Hash| Throw409["Throw 409 CONFLICT (IDEMPOTENCY_CONFLICT)"]
    
    IdempCheck -->|Key is New| ValidateLimits{"Validate Limits:\n- File size <= 5MB\n- Header count <= 100\n- Row count <= 20,000"}
    
    ValidateLimits -->|Exceeded| Return400["Return 400 BAD_REQUEST (File limit exceeded)"]
    ValidateLimits -->|Pass| StreamParse["DatasetFileParser.parse()\n- Safe XML / UTF-8 CSV Stream\n- Identify null cells, type guesses, duplicates"]
    
    StreamParse --> InsertDataset["INSERT INTO public.dataset\n- status: 'PENDING_REVIEW'\n- row_count, column_count, findings\n- request_fingerprint (SHA-256)"]
    
    InsertDataset --> InsertRows["Batch INSERT first 100 rows into public.dataset_row\n(Stored as JSON text arrays)"]
    
    InsertRows --> AuditLog["Log Activity: DATASET_UPLOADED"]
    AuditLog --> ReturnPreview["Return 201 Created + Preview DTO (First 20 rows)"]
    ReturnPreview --> UIReview["UI Displays 'Needs Review' Badge & Review Button"]
```

---

## Diagram 28: Dataset Lifecycle (Confirmation, Ingestion, & Deletion)

### Beginner Explanation
A dataset goes through a clear life cycle:
1. **Uploaded:** Staged in review mode.
2. **Reviewed:** The user confirms column names (like which column has the order date and which has the price).
3. **Imported:** Status changes to "Ready", unlocking live charts and sales analytics.
4. **Deleted:** If a dataset was uploaded by mistake, the owner can delete it, wiping its rows and updating analytics.

### Technical Explanation
State machine transitions for `public.dataset` managed via `POST .../confirm` and `DELETE ...`:

```mermaid
stateDiagram-v2
    [*] --> PENDING_REVIEW: Upload & In-Memory Parse
    
    state PENDING_REVIEW {
        PreviewRows: Preview first 20 rows
        InspectFindings: Check missing values & type guesses
        MapColumns: User verifies column header names
    }
    
    PENDING_REVIEW --> IMPORTED: User clicks 'Review Schema & Confirm Import'\n(POST /datasets/{id}/confirm)
    
    state IMPORTED {
        ActiveTelemetry: Available for Sales & Health Calculations
        PaginateRows: GET /datasets/{id}/rows (Pages 1 to 100)
    }
    
    PENDING_REVIEW --> REJECTED: User rejects import or invalid schema
    
    IMPORTED --> [*]: OWNER deletes dataset (Cascades to dataset_row & config)
    REJECTED --> [*]: Automatic or manual cleanup
```

---

## Diagram 29: Analytics and KPI Calculation Workflow

### Beginner Explanation
How does Soho Suite know your total revenue, average order value, and top selling products? When you view the Analytics screen, the server reads the confirmed sales records, sums up sales within your selected date range, detects your highest-selling products, and calculates percentage growth compared to earlier periods.

### Technical Explanation
The calculation pipeline in `AnalyticsService.java` and `SalesMetricsCalculator.java` processes stored dataset rows matching the business date configuration:

```mermaid
flowchart TD
    UserReq["GET /api/businesses/{id}/analytics/overview?from=2026-01-01&to=2026-03-31"] --> Service["AnalyticsService.getOverview()"]
    
    Service --> FetchConfig["Query public.dataset_analytics_config\nFind mapped columns (date, sales, product, quantity)"]
    
    FetchConfig --> ConfigExists{"Is Config Present & Dataset IMPORTED?"}
    ConfigExists -->|No| ReturnEmpty["Return MetricStatus.UNAVAILABLE\n('No confirmed dataset configured for analytics')"]
    
    ConfigExists -->|Yes| StreamRows["Query public.dataset_row for active dataset"]
    
    StreamRows --> FilterDates["Filter rows where order_date between 'from' and 'to'"]
    
    FilterDates --> CalcMetrics["SalesMetricsCalculator:\n1. Total Sales Amount: sum(sales_amount)\n2. Total Orders: count(distinct order_id)\n3. Average Order Value: total_sales / total_orders\n4. Top Products: group by product_name, sum(amount), sort desc\n5. Period Comparison: calculate salesChangePercent vs prior window"]
    
    CalcMetrics --> ReturnDTO["Return AnalyticsOverviewResponse DTO\n(Available MetricResults with values & currencies)"]
```

---

## Diagram 30: Dashboard Data-Loading Workflow

### Beginner Explanation
When you open your Soho Suite dashboard in the morning, the frontend needs to load several widgets at once: the top revenue metric, the business health score, the inventory alert banner, and the recent activity feed. Instead of making you wait for each one one-by-one, the app loads them together and smoothly renders each card as soon as it's ready.

### Technical Explanation
The dashboard loading pattern implemented in `frontend/src/features/OverviewPage.tsx` executes concurrent asynchronous fetches with non-blocking error boundaries:

```mermaid
flowchart TD
    Mount["OverviewPage.tsx Mounts"] --> ForkFetches["Trigger Concurrent API Requests (Promise.allSettled)"]
    
    ForkFetches --> Req1["GET /api/businesses/{id}/analytics/overview"]
    ForkFetches --> Req2["GET /api/businesses/{id}/analytics/health-score"]
    ForkFetches --> Req3["GET /api/businesses/{id}/inventory?page=0&size=5"]
    ForkFetches --> Req4["GET /api/businesses/{id}/activity?page=0&size=10"]
    
    Req1 --> Card1["Revenue & Orders KPI Cards"]
    Req2 --> Card2["Health Score Gauge (0 - 100)"]
    Req3 --> Card3["Low Stock Reorder Alerts"]
    Req4 --> Card4["Recent Workspace Audit Activity"]
    
    Card1 --> FinalRender["Render Dashboard Layout"]
    Card2 --> FinalRender
    Card3 --> FinalRender
    Card4 --> FinalRender
```

---

## Diagram 31: Expense Management Workflow

### Beginner Explanation
Tracking expenses is essential for knowing your actual profit. A manager logs rent, utilities, inventory purchases, or payroll. Soho Suite records the expense under a category, subtracts it from sales, and updates your operating profit margin.

### Technical Explanation
Managed via `ExpenseController.java` (`POST /api/businesses/{id}/expenses`) and `ExpenseService.java`, mutating `public.business_expense`:

```mermaid
sequenceDiagram
    autonumber
    actor Manager as Manager / Owner
    participant UI as ExpensesPage.tsx
    participant Ctrl as ExpenseController
    participant Serv as ExpenseService
    participant DB as PostgreSQL (public.business_expense)
    participant Health as BusinessHealthScoreService

    Manager->>UI: Enters $1,200, category "UTILITIES", date "2026-11-01", description "Electricity bill"
    UI->>Ctrl: POST /api/businesses/{id}/expenses\n{ "amount": 1200.00, "category": "UTILITIES", "date": "2026-11-01" }
    Ctrl->>Serv: logExpense(businessId, request)
    Serv->>Serv: Validate category and positive amount
    Serv->>DB: INSERT INTO business_expense (business_id, amount, category, expense_date)
    DB-->>Serv: Saved Expense Row
    Serv-->>Ctrl: ExpenseResponse DTO
    Ctrl-->>UI: 201 Created
    UI->>Health: Recomputes Operating Profitability in Health Score
    UI->>Manager: Updates Expense Ledger & Total Spend Card
```

---

## Diagram 32: Inventory Management Workflow

### Beginner Explanation
Small retailers need to know when stock is running low so they don't run out of popular items. You add products with a reorder threshold (like 10 units). Whenever stock is added or sold, Soho Suite updates the balance. If stock dips below your threshold, an alert warning appears automatically.

### Technical Explanation
Managed via `InventoryController.java` and `InventoryService.java`. Concurrency-safe inventory movements update `public.inventory_movement` and adjust `public.inventory_item.current_stock`:

```mermaid
flowchart TD
    Action["Manager Records Stock Movement\n(POST /inventory/{id}/movement)"] --> Validate["Validate Input: quantity > 0, movementType (IN, OUT, ADJUSTMENT, SALE)"]
    
    Validate --> Lock["Acquire Row Lock on inventory_item (Pessimistic/Optimistic)"]
    Lock --> CheckType{"Movement Type"}
    
    CheckType -->|IN / RETURN| AddStock["newBalance = current_stock + quantity"]
    CheckType -->|OUT / SALE| SubStock["newBalance = current_stock - quantity"]
    CheckType -->|ADJUSTMENT| SetStock["newBalance = quantity"]
    
    SubStock --> CheckNegative{"Is newBalance < 0?"}
    CheckNegative -->|Yes| RejectOversell["Throw 400 BAD_REQUEST\n('Stock cannot be reduced below zero')"]
    CheckNegative -->|No| SaveMove["INSERT INTO inventory_movement\nUPDATE inventory_item SET current_stock = newBalance"]
    AddStock --> SaveMove
    SetStock --> SaveMove
    
    SaveMove --> CheckReorder{"Is newBalance <= reorder_level?"}
    CheckReorder -->|Yes| TriggerAlert["Flag Item as 'LOW_STOCK'\nDisplay Warning Pill on Dashboard"]
    CheckReorder -->|No| Healthy["Status: 'HEALTHY'"]
```

---

## Diagram 33: Team Invitations and Collaboration Workflow

### Beginner Explanation
Business owners can invite managers or accountants to their workspace by email. Soho Suite creates a secure invitation token and sends an invite link. When the colleague clicks the link, they join the workspace with the exact permissions assigned by the owner.

### Technical Explanation
Managed via `BusinessInvitationController.java` and `BusinessCollaborationService.java`:

```mermaid
sequenceDiagram
    autonumber
    actor Owner as Business Owner
    actor Colleague as Invited Colleague
    participant Frontend as TeamPage.tsx
    participant CollabCtrl as BusinessInvitationController
    participant CollabServ as BusinessCollaborationService
    participant DB as PostgreSQL

    Owner->>Frontend: Enters "colleague@example.com", role "MANAGER", clicks "Send Invite"
    Frontend->>CollabCtrl: POST /api/businesses/{id}/invitations\n{ "email": "colleague@example.com", "role": "MANAGER" }
    CollabCtrl->>CollabServ: createInvitation(businessId, request)
    CollabServ->>CollabServ: Generate cryptographically random token (UUID)
    CollabServ->>DB: INSERT INTO business_invitation (business_id, email, role, token, expires_at)
    DB-->>CollabServ: Stored Invitation
    CollabServ-->>CollabCtrl: InvitationResponse (includes invite link)
    CollabCtrl-->>Frontend: 201 Created
    
    Owner->>Colleague: Shares invite link (or automated email dispatched)
    Colleague->>Frontend: Navigates to /invitations/accept?token=xyz123
    Frontend->>CollabCtrl: POST /api/businesses/invitations/accept\n{ "token": "xyz123" }
    CollabCtrl->>CollabServ: acceptInvitation(token, colleagueIdentity)
    CollabServ->>DB: INSERT INTO business_membership (business_id, user_id, role = MANAGER)
    CollabServ->>DB: UPDATE business_invitation SET status = 'ACCEPTED'
    CollabServ-->>Frontend: 200 OK (Membership Confirmed)
    Frontend->>Colleague: Opens workspace with Manager privileges
```

---

## Diagram 34: Activity Logging Workflow (Audit Trail)

### Beginner Explanation
To keep your business records safe and accountable, Soho Suite maintains a digital flight recorder called the Activity Log. Whenever a dataset is uploaded, inventory is changed, an expense is logged, or a team member is added, an unchangeable audit record is saved showing who did it, what they did, and the exact timestamp.

### Technical Explanation
The append-only audit trail is implemented across services via `BusinessActivityService.java` writing to `public.business_activity`:

```mermaid
flowchart LR
    EventTrigger["Business Mutation Occurs\n(e.g. Dataset Staged, Inventory Modified, Member Added)"] --> BuildEvent["Construct BusinessActivityEvent:\n- business_id\n- actor_firebase_uid\n- action ('DATASET_UPLOADED', 'STOCK_ADJUSTED')\n- entity_type ('inventory_item')\n- entity_id ('42')\n- details (JSON / plain text)\n- occurred_at (UTC Timestamp)"]
    
    BuildEvent --> WriteAudit["BusinessActivityRepository.save(event)"]
    WriteAudit --> DB[("PostgreSQL\npublic.business_activity\n(Append-Only)")]
    
    DB --> UI["ActivityPage.tsx:\nGET /api/businesses/{id}/activity\nRenders chronological timeline for Owner & Managers"]
```

---

## Diagram 35: Report Generation and CSV Export Workflow

### Beginner Explanation
When it's tax time or an owner wants to share their numbers with an investor, they can download a clean report. The owner clicks "Export Summary", and the server bundles sales totals, expense breakdowns, and inventory valuations into an instant CSV spreadsheet download.

### Technical Explanation
Managed via `ReportExportController.java` (`GET /api/businesses/{id}/reports/summary`) and `ReportExportService.java`, returning streaming CSV formatted attachments:

```mermaid
sequenceDiagram
    autonumber
    actor Owner as Business Owner
    participant UI as ReportsPage.tsx
    participant Ctrl as ReportExportController
    participant Serv as ReportExportService
    participant DB as PostgreSQL

    Owner->>UI: Selects date range Q1 2026, clicks "Export Financial Summary (CSV)"
    UI->>Ctrl: GET /api/businesses/{id}/reports/summary?format=csv&from=2026-01-01&to=2026-03-31
    Ctrl->>Serv: generateSummaryCsv(businessId, from, to)
    Serv->>DB: Query aggregated sales, expenses, and inventory values
    DB-->>Serv: Aggregate datasets
    Serv->>Serv: Build CSV stream with headers: Metric, Category, Value, Currency
    Serv-->>Ctrl: Byte array / StreamingResponseBody (Content-Type: text/csv)
    Ctrl-->>UI: 200 OK\nHeader: Content-Disposition: attachment; filename="soho-summary-q1.csv"
    UI->>Owner: Browser triggers instant file download dialog
```
