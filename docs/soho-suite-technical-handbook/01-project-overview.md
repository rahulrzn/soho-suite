# 01 — Project Overview

> **Handbook Module:** 01 / Project Overview  
> **Source Commit:** `9043d77` on branch `main`  
> **Target Audience:** Full-stack engineers, architects, beginners, and technical evaluators  

---

## 1. Executive Summary

### Level 1 — Beginner Explanation
Small business owners (retail shopkeepers, cafe owners, e-commerce sellers, and independent service providers) face a daily operational headache: their business data is scattered everywhere. Receipts are in the cash register, bank statements are in PDF format, inventory is scribbled in notebooks or spreadsheets, and customer lists sit in email accounts. 

Traditional business intelligence (BI) platforms (like Tableau, PowerBI, or Looker) are built for giant corporations with dedicated IT teams. They require users to know SQL, understand data warehousing concepts, and pay expensive monthly fees. 

**Soho Suite** changes that. It is an affordable, all-in-one business management and self-service analytics application. A shop owner can upload a sales spreadsheet, and within seconds, Soho Suite automatically cleans the data, calculates their revenue, monitors inventory levels, tracks expenses, and provides an easy-to-read "Business Health Score" from 0 to 100—no technical knowledge required.

### Level 2 — Technical Explanation
Soho Suite is architected as a decoupled, multi-tenant monorepo comprising:
* **Frontend:** A React 19 Single Page Application (SPA) bundled with Vite, typed with TypeScript, styled using Tailwind CSS v4, and visualized with Recharts.
* **Backend:** A stateless Spring Boot 4.1.1 modular monolith built on Java 25, utilizing Spring Data JPA, Hibernate, and Flyway.
* **Database:** A relational PostgreSQL 16+ database schema enforcing tenant isolation via foreign key scoping and database triggers.
* **Authentication:** Federated client-side authentication managed via Google Firebase Authentication (RS256 JWT tokens) paired with server-side token verification using Firebase Admin SDK 9.11.0.
* **Deployment:** Containerized via a multi-stage Docker build, engineered to execute within Render's free tier memory constraints (512 MB cgroup boundary, with JVM heap capped at 60%).

---

## 2. Problems Soho Suite Solves

| Problem Faced by SMBs | How Soho Suite Solves It | Technical Implementation |
| :--- | :--- | :--- |
| **Data Fragmentation** | Consolidates disparate CSV/XLSX spreadsheets, POS records, and expenses in one central workspace. | Ingestion engine (`DatasetService.java`, `DatasetFileParser.java`) parses and indexes rows into `public.dataset_row`. |
| **Dirty / Malformed Data** | Automatically detects duplicate rows, missing values, empty column titles, and mismatched types before data is used. | Schema detection engine analyzes first 100 rows and outputs structured data quality `findings` in JSON format. |
| **Lack of Financial Clarity** | Computes true operating profit by subtracting logged operational expenses from imported sales. | `AnalyticsService.java` calculates dynamic margins and feeds `HealthScoreCalculator.java`. |
| **Inventory Stockouts** | Warns owners when stock drops below minimum thresholds before items run out of stock. | `InventoryService.java` tracks stock movements with concurrency protection and flags items below `reorder_level`. |
| **Unaccountable Team Changes** | Records who uploaded files, updated stock, or recorded expenses in a digital audit log. | Append-only `public.business_activity` table logging user UID, action, and timestamps. |

---

## 3. Implemented vs. Planned Features (Truth Audit)

As of commit `9043d77`, the repository features have been strictly audited against actual implementation code:

```mermaid
pie title Feature Implementation Status in Codebase
    "Fully Implemented" : 65
    "Partially Implemented / MVP" : 20
    "Configured but External" : 10
    "Planned / Future Work" : 5
```

### 3.1 Fully Implemented & Tested
1. **User Authentication & Profile:** Firebase sign-in, token validation filter, email verification gating, and user profile persistence (`UserController.java`, `UserProfileTests.java`).
2. **Business Workspace Management:** Creation, legal entity attributes, location metadata, tax registration records, and URL slug generation (`BusinessService.java`, `BusinessModelTests.java`).
3. **Multi-User Collaboration & RBAC:** Role enforcement (`OWNER`, `MANAGER`, `VIEWER`), invitation token handshakes, and 2-step ownership transfers (`BusinessCollaborationService.java`, `BusinessMembershipTests.java`).
4. **Dataset Upload & Staging:** Multipart CSV/XLSX upload, idempotency key verification, SHA-256 fingerprinting, stream parsing, and data preview (`DatasetService.java`, `DatasetIdempotencyTests.java`).
5. **Schema Review & Confirmation:** Column mapping review, duplicate header detection, validation, and transition to `IMPORTED` state.
6. **Sales Analytics Telemetry:** Revenue aggregation, sales volume, average order value, top product rankings, and period-over-period comparisons (`SalesMetricsCalculator.java`).
7. **Business Health Score Engine:** Multi-factor weighted assessment (0–100) combining profitability, sales growth, and dataset freshness, with factor limitations disclosure (`HealthScoreCalculator.java`).
8. **Operational Inventory:** Catalog management, stock balance updates, and transaction logging (`InventoryService.java`).
9. **Expense Tracking:** Expense logging, categorized breakdown, and operational margin integration (`ExpenseService.java`).
10. **Audit Logging:** Immutable chronological activity timeline (`BusinessActivityService.java`).
11. **Export Engine:** Streaming financial summary CSV downloads (`ReportExportService.java`).

### 3.2 Partially Implemented / MVP Boundaries
1. **Dataset Storage:** Stored as JSON string arrays in `public.dataset_row` without persisting the original raw binary file on disk (no file download feature).
2. **Health Score Factors:** Cash runway and inventory turnover factors are defined in the mathematical model but evaluate to `MetricStatus.UNAVAILABLE` unless dedicated bank feed data is supplied.
3. **Workspace Switcher:** Frontend defaults to the primary active business; multi-workspace switching UI is simplified.

### 3.3 Planned / Future Roadmaps (Not in Codebase)
* **Databricks / PySpark / Delta Lake:** Not present in runtime code. Identified purely as future data lakehouse options.
* **AI Business Insights / LLM Explanations:** Planned for Phase 2; not currently compiled or wired into backend controllers.
* **Direct Bank API Integration (Plaid / Yodlee):** Expenses are currently logged manually or via dataset ingestion.

---

## 4. Architectural Philosophy

1. **Safety First, Never Guess:** When data is uploaded, it is staged in `PENDING_REVIEW`. The system never silently rewrites data or guesses column headers without owner confirmation.
2. **Stateless Scalability:** The backend holds no session state in memory. Any instance can service any request as long as the incoming token is valid.
3. **Low-Resource Resilience:** Tuned specifically to thrive on constrained free-tier cloud containers (512 MB RAM) with fast boot times and graceful memory capping.
4. **Transparent Math:** Every analytics metric and health score discloses its exact formula, inputs, and limitations.

---

*Continue reading:* [02 — System Architecture](02-system-architecture.md)
