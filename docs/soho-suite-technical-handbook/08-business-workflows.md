# 08 — Business Workflows & Execution Mechanics

> **Handbook Module:** 08 / Business Workflows  
> **Source Commit:** `9043d77` on branch `main`  
> **Related Diagrams:** [Business Workflow Diagrams](diagrams/business-workflows.md) (Diagrams 25 to 35)  

---

## 1. Overview of Core Business Workflows

### Level 1 — Beginner Explanation
Running a business involves repeating key everyday activities: setting up your store, uploading yesterday's sales figures, checking what inventory is running low, writing down bills you paid, and inviting your store manager to help out. 
This chapter walks through how Soho Suite turns each of these real-world tasks into smooth, error-free digital workflows.

### Level 2 — Technical Explanation
This chapter details the sequential coordination between the React frontend, REST controllers, transactional domain services, functional calculators, and database persistence layers across eleven distinct business scenarios.

---

## 2. Detailed Workflow Catalog

### Workflow 1: User Registration & Onboarding
*Diagram reference:* [Diagram 25 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-25-user-registration-and-login-workflow)
1. **User Action:** The user inputs full name, email, and password on the registration form.
2. **Identity Creation:** The React frontend invokes `createUserWithEmailAndPassword(auth, email, password)` via Firebase Client SDK.
3. **Verification Dispatch:** Firebase dispatches an email containing an out-of-band verification link.
4. **Email Confirmation:** The user clicks the link. Firebase marks `email_verified = true`.
5. **Session Bootstrap:** The user logs in. The frontend retrieves the ID token and calls `GET /api/users/me`.
6. **Backend Sync:** If no record exists in `public.users`, `UserService.java` inserts the new profile row (`firebase_uid`, `email`, `created_at`).

---

### Workflow 2: Business Workspace Creation
*Diagram reference:* [Diagram 26 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-26-businessworkspace-creation--onboarding-workflow)
1. **User Action:** From the onboarding screen, the user enters business name (e.g. "Acme Roasters"), currency (`USD`), and timezone (`America/New_York`).
2. **REST Dispatch:** The frontend sends `POST /api/businesses` with Bearer auth.
3. **Slug Generation:** `BusinessService.java` normalizes the name into a unique URL slug (`acme-roasters`).
4. **Atomic Transaction:** Within a single `@Transactional` boundary:
   * Inserts the new business into `public.business`.
   * Inserts the caller into `public.business_membership` with role `OWNER`.
5. **State Initialization:** The frontend receives the created business DTO and sets it as the active workspace in `WorkspaceContext`.

---

### Workflow 3: Dataset Upload, Validation & Staging
*Diagram reference:* [Diagram 27 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-27-dataset-upload-validation--staging-workflow)
1. **User Action:** The manager drags a 10,000-row CSV file into the upload zone.
2. **Idempotency Fingerprint:** The frontend generates a unique UUID (`Idempotency-Key` header) and sends `POST /api/businesses/{id}/datasets`.
3. **Idempotency Gate:** `DatasetService.java` checks `public.dataset` for `(business_id, idempotency_key)`:
   * If key exists and file SHA-256 matches: returns existing staged preview (200 OK).
   * If key exists but file bytes differ: throws `409 IDEMPOTENCY_CONFLICT`.
4. **Resource Constraints:** Validates file size (max 5 MB), row count (max 20,000), and column count (max 100).
5. **Streaming Ingestion:** `DatasetFileParser.java` streams rows in memory without creating temporary disk files:
   * Gauges column data types (`DATE`, `NUMBER`, `TEXT`).
   * Counts missing cell values per column.
   * Identifies blank or duplicate column headers.
6. **Database Staging:** Saves dataset metadata with `status = 'PENDING_REVIEW'` and writes the first 100 preview rows into `public.dataset_row` as JSON string arrays.

---

### Workflow 4: Schema Review & Confirmation
*Diagram reference:* [Diagram 28 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-28-dataset-lifecycle-confirmation-ingestion--deletion)
1. **User Action:** The user reviews the 20-row preview on `/datasets/:id`, inspects data quality findings, modifies any column header titles, and clicks "Review Schema & Confirm Import".
2. **REST Dispatch:** The frontend sends `POST /api/businesses/{id}/datasets/{id}/confirm` containing the approved column names array.
3. **Validation:** `DatasetService.java` validates that column names are non-empty and unique.
4. **State Transition:** Updates `public.dataset` status from `PENDING_REVIEW` to `IMPORTED`, records `imported_at = now()`, and creates a default column mapping in `public.dataset_analytics_config`.
5. **Telemetry Unlocked:** Live sales and health score analytics immediately become available for this dataset.

---

### Workflow 5: Sales Analytics & KPI Calculation
*Diagram reference:* [Diagram 29 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-29-analytics-and-kpi-calculation-workflow)
1. **User Action:** The user navigates to `/analytics` and selects a date range (e.g. Q1 2026).
2. **REST Dispatch:** Frontend requests `GET /api/businesses/{id}/analytics/overview?from=...&to=...`.
3. **Row Fetch:** `AnalyticsService.java` loads stored rows from `public.dataset_row` for the active imported dataset.
4. **Calculation Pipeline:** `SalesMetricsCalculator.java`:
   * Filters rows where date falls within the selected window.
   * Calculates total sales revenue and order volume.
   * Aggregates sales by product name to produce the top 5 product ranking.
   * Compares revenue against the prior period to calculate `salesChangePercent`.
5. **Visualization:** The frontend renders Recharts revenue curves and product performance tables.

---

### Workflow 6: Business Health Score Computation
*Diagram reference:* [Diagram 30 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-30-dashboard-data-loading-workflow)
1. **Orchestration:** `BusinessHealthScoreService.java` retrieves analytics overview metrics, total recorded expenses in the business currency, and dataset import recency.
2. **Algorithm Execution:** `HealthScoreCalculator.java` evaluates 5 dimensions:
   * **Profitability:** Computes operating margin against a 55% benchmark.
   * **Revenue Growth:** Scales `salesChangePercent` against a baseline of 50.
   * **Cash Flow:** Checks cash reserve inputs (or flags unavailable).
   * **Inventory Turnover:** Checks cost of goods sold (or flags unavailable).
   * **Data Freshness:** Degrades score linearly if dataset is older than 100 days.
3. **Factor Gating:** If at least 3 factors are computable, it calculates the weighted average (0–100) and returns `status: "AVAILABLE"`. If fewer than 3 factors exist, it returns `status: "INSUFFICIENT_DATA"` with transparent explanations.

---

### Workflow 7: Inventory Management & Stock Alerting
*Diagram reference:* [Diagram 32 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-32-inventory-management-workflow)
1. **Cataloging:** Manager adds a product (SKU, name, unit cost, unit price, and reorder level).
2. **Movement Recording:** When shipments arrive, staff log an `IN` movement of 50 units (`POST /inventory/{id}/movement`).
3. **Balance Update:** `InventoryService.java` acquires a row-level lock, calculates `newBalance = current_stock + quantity`, records the movement in `public.inventory_movement`, and updates `public.inventory_item`.
4. **Threshold Evaluation:** If `current_stock <= reorder_level`, Soho Suite automatically renders a warning badge (`LOW_STOCK`) on the dashboard.

---

### Workflow 8: Expense Logging & Cash Outflows
*Diagram reference:* [Diagram 31 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-31-expense-management-workflow)
1. **User Action:** Owner records a monthly utility bill ($350, Category: `UTILITIES`).
2. **REST Dispatch:** `POST /api/businesses/{id}/expenses`.
3. **Validation & Storage:** `ExpenseService.java` verifies that the amount is positive, matches the business currency, and persists to `public.business_expense`.
4. **Profit Integration:** The new expense automatically recalculates operating profit margins on the analytics and health score dashboards.

---

### Workflow 9: Team Invitations & Multi-User Collaboration
*Diagram reference:* [Diagram 33 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-33-team-invitations-and-collaboration-workflow)
1. **Invite Generation:** Owner sends an invite to `manager@example.com` with role `MANAGER`.
2. **Token Creation:** `BusinessCollaborationService.java` generates a secure cryptographic token and inserts a pending row into `public.business_invitation` (expires in 7 days).
3. **Redemption:** The invited manager opens the link and submits `POST /api/businesses/invitations/accept`.
4. **Membership Grant:** Soho Suite links the manager's user ID to the workspace in `public.business_membership`.

---

### Workflow 10: Immutable Activity Logging
*Diagram reference:* [Diagram 34 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-34-activity-logging-workflow-audit-trail)
1. **System Triggers:** Any mutative action (dataset upload, schema confirmation, inventory movement, expense logging, invitation) triggers `BusinessActivityService.recordEvent()`.
2. **Audit Storage:** Inserts an immutable row into `public.business_activity` containing actor UID, action name, target entity, and timestamp.
3. **Audit Inspection:** Owners and managers inspect the timeline on `/activity` to audit changes.

---

### Workflow 11: Financial Snapshot & CSV Export
*Diagram reference:* [Diagram 35 in diagrams/business-workflows.md](diagrams/business-workflows.md#diagram-35-report-generation-and-csv-export-workflow)
1. **User Action:** The accountant selects Q1 and clicks "Export CSV".
2. **REST Dispatch:** `GET /api/businesses/{id}/reports/summary?format=csv&from=...&to=...`.
3. **Data Aggregation:** `ReportExportService.java` compiles revenue, categorized expenses, and inventory asset valuation into a streaming CSV file.
4. **File Delivery:** The browser automatically receives and saves `soho-summary.csv`.

---

*Continue reading:* [09 — Data and Analytics](09-data-and-analytics.md)
