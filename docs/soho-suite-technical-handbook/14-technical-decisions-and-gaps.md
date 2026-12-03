# 14 — Technical Decisions, Gaps & Architectural Audit

> **Handbook Module:** 14 / Technical Decisions & Gaps  
> **Source Commit:** `9043d77` on branch `main`  
> **Audit Status:** Comprehensive Static & Dynamic Code Inspection  

---

## 1. Executive Summary & Audit Philosophy

### Level 1 — Beginner Explanation
No software system is ever 100% finished. In professional software engineering, high-performing teams conduct regular "architecture audits" to look at their code with brutal honesty:
* What features are working great today?
* What features are only half-finished?
* What parts might slow down when 10,000 customers join?
* What security or data risks need to be watched closely?
This document is Soho Suite's honest engineering report card.

### Level 2 — Technical Explanation
This document records an objective architectural review of the codebase at commit `9043d77`. Each finding is prioritized by risk level (**Critical**, **High**, **Medium**, **Low**) and categorized by implementation state (**Implemented**, **Partially Implemented**, **Configured but External**, **Planned**, **Missing**).

---

## 2. Implementation Status Scorecard

```text
========================================================================
SOHO SUITE IMPLEMENTATION STATUS SUMMARY
========================================================================
[IMPLEMENTED]             User Authentication (Firebase RS256 Bearer Token)
[IMPLEMENTED]             Email Verification Mandatory Policy
[IMPLEMENTED]             Multi-Tenant Workspace Partitioning
[IMPLEMENTED]             Single Owner Enforcement (Partial Unique Index V11)
[IMPLEMENTED]             2-Step Business Ownership Transfer Handshake
[IMPLEMENTED]             Dataset Stream Parser (CSV & Safe SAX XML for XLSX)
[IMPLEMENTED]             Dataset Idempotency & SHA-256 Fingerprint Checks
[IMPLEMENTED]             Schema Review & Column Confirmation Pipeline
[IMPLEMENTED]             Sales Metrics Calculator (Revenue, AOV, Top Items)
[IMPLEMENTED]             Business Health Score Engine (Weighted 5-Factor Math)
[IMPLEMENTED]             Inventory Catalog & Concurrency-Safe Movements
[IMPLEMENTED]             Operating Expense Ledger & Category Tracking
[IMPLEMENTED]             Append-Only Business Activity Audit Trail
[IMPLEMENTED]             Financial Summary Streaming CSV Export
[IMPLEMENTED]             Multi-Stage Production Dockerfile (Java 25 JRE)
------------------------------------------------------------------------
[PARTIALLY IMPLEMENTED]   Dataset Row Storage (JSON Text Array, First 100 Rows)
[PARTIALLY IMPLEMENTED]   Health Score Gating (Cash Runway & Turnover marked unavailable)
[PARTIALLY IMPLEMENTED]   Workspace Switcher UI (Defaults to primary business)
------------------------------------------------------------------------
[CONFIGURED BUT EXTERNAL] Render Web Service Compute (Docker Runtime)
[CONFIGURED BUT EXTERNAL] Cloudflare Pages Edge CDN
[CONFIGURED BUT EXTERNAL] Neon PostgreSQL Managed Database
------------------------------------------------------------------------
[PLANNED / NOT IN CODE]   Databricks / PySpark / Delta Lake (Future roadmap only)
[PLANNED / NOT IN CODE]   AI Business Insights / Natural Language Queries
[PLANNED / NOT IN CODE]   Direct Bank Open-Banking Sync (Plaid/Yodlee)
========================================================================
```

---

## 3. Prioritized Risk & Gap Analysis

### 3.1 Critical Priority Issues

#### Finding CRIT-01: In-Memory Dataset Processing Boundary
* **Category:** Performance & Scalability
* **Status:** Implemented with Limits
* **Technical Detail:** Currently, `DatasetFileParser.java` processes CSV and XLSX files in memory during the HTTP request thread. Although hard limits (5 MB, 20,000 rows) protect the heap, uploading an exceptionally complex XLSX file with dense formulas under high concurrent user load could place pressure on the 512 MB container ceiling.
* **Architectural Recommendation:** In Phase 2, decouple dataset ingestion by uploading raw files directly to S3 / Cloudflare R2 presigned URLs and processing them asynchronously via a background queue (e.g. RabbitMQ or AWS SQS).

---

### 3.2 High Priority Issues

#### Finding HIGH-01: Health Score Data Availability Gating
* **Category:** Feature Completeness
* **Status:** Partially Implemented
* **Technical Detail:** `HealthScoreCalculator.java` evaluates 5 factors: profitability, revenue growth, cash flow, inventory turnover, and data freshness. Because cash balances and inventory cost-of-goods-sold are not yet integrated into a unified general ledger, Cash Flow and Inventory Turnover evaluate to `MetricStatus.UNAVAILABLE`.
* **Impact:** The engine relies on the remaining 3 factors (profitability, sales growth, and dataset freshness) to meet its minimum 3-factor gating threshold. If an owner does not record expenses, only 2 factors remain available, causing the health score to output `INSUFFICIENT_DATA`.
* **Architectural Recommendation:** Add a dedicated cash-on-hand tracking widget to allow owners to input current bank balances manually.

#### Finding HIGH-02: Missing Server-Side Dataset List Pagination
* **Category:** Database Performance
* **Status:** Partially Implemented
* **Technical Detail:** `GET /api/businesses/{id}/datasets` returns all dataset metadata rows for that business in an unpaginated list. While this works seamlessly for dozens of datasets, an active business with hundreds of historical uploads could experience slower list queries over time.
* **Architectural Recommendation:** Introduce Spring Data `Pageable` parameters (`?page=0&size=20`) to the dataset list endpoint.

---

### 3.3 Medium Priority Issues

#### Finding MED-01: Missing CI/CD Workflow Files in Repository
* **Category:** DevOps
* **Status:** Configured but External
* **Technical Detail:** The repository contains no `.github/workflows/` directory. Automated builds and deployments are triggered externally via Cloudflare Pages and Render webhooks.
* **Architectural Recommendation:** Add GitHub Actions workflows (`.github/workflows/ci.yml`) to automatically execute `./mvnw test` and `npm test` on every pull request before merging to `main`.

#### Finding MED-02: Single Active Workspace UI Friction
* **Category:** Frontend UX
* **Status:** Partially Implemented
* **Technical Detail:** The backend fully supports a user belonging to multiple independent businesses. However, the frontend currently selects the first business in the list as active.
* **Architectural Recommendation:** Implement an interactive dropdown workspace switcher in the top navigation bar.

---

### 3.4 Low Priority Issues

#### Finding LOW-01: Original Binary File Discard
* **Category:** Feature Completeness
* **Status:** Design Decision
* **Technical Detail:** Soho Suite deliberately discards the original raw `.csv` or `.xlsx` binary file after parsing rows into `public.dataset_row`. This simplifies storage and eliminates local filesystem cleanup, but prevents users from re-downloading the exact original uploaded spreadsheet.
* **Architectural Recommendation:** If raw file retrieval is needed, archive uploaded blobs to Cloudflare R2.

---

## 4. Key Architectural Decisions Recorded (ADRs)

1. **ADR-01: Multi-Stage Containerization:** Chose a multi-stage Docker build separating JDK 25 compilation from JRE 25 runtime, keeping production image size minimal and running as non-root user `soho`.
2. **ADR-02: JVM Memory Allocation for 512MB RAM:** Standardized on `-XX:+UseContainerSupport` and `-XX:MaxRAMPercentage=60.0` to reserve ~205 MB for Metaspace, threads, and container overhead, defeating OOM kills.
3. **ADR-03: JSON Row Representation:** Chose to store dataset preview rows as JSON text arrays in `public.dataset_row`, providing durable previews without dynamic schema creation.
4. **ADR-04: Mandatory Email Verification Gate:** Gated all business operations behind `user.isEmailVerified()`, ensuring zero unconfirmed identities create workspaces.
5. **ADR-05: Exactly One Owner via Database Index:** Implemented a PostgreSQL partial unique index on `business_membership` (`V11`) to prevent multiple conflicting workspace owners.

---

*Continue reading:* [15 — Glossary](15-glossary.md)
