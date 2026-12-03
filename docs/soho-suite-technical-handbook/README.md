# Soho Suite — Technical Handbook & Architecture Blueprint

> **Repository:** `rahulrzn/soho-suite`  
> **Source Commit:** `9043d77` on branch `main`  
> **Target Audience:** Full-stack developers, software architects, DevOps engineers, beginners, and technical interviewers  
> **Documentation Root:** `docs/soho-suite-technical-handbook/`  

---

## 1. Welcome to the Soho Suite Handbook

Welcome to the definitive architectural handbook and technical guide for **Soho Suite**. 

This handbook is designed as a **two-level documentation suite**:
* **Level 1 (Beginner-Friendly Explanation):** Clear conceptual analogies, plain-English explanations, and real-world small business context.
* **Level 2 (Technical Specification):** Deep technical implementation details, exact file paths, class names, method signatures, SQL migrations, DTOs, security filters, and 52 comprehensive Mermaid architecture diagrams.

```mermaid
flowchart LR
    User["Small Business Owner / Staff"] -->|HTTPS Web App| Frontend["React 19 Frontend\n(Cloudflare Pages)"]
    Frontend -->|REST API over TLS| Backend["Spring Boot 4.1.1 API\n(Render Docker Container)"]
    Backend -->|JDBC over TLS| Database[("Neon PostgreSQL 16+\n(Multi-Tenant Relational)")]
    Frontend -->|Identity Auth| Firebase["Google Firebase Auth\n(JWT Bearer Tokens)"]
    Backend -->|Cryptographic Verification| Firebase
```

---

## 2. What is Soho Suite?

**Soho Suite** is an affordable, modular, and privacy-conscious business management and self-service analytics platform engineered for small businesses, independent retailers, cafes, and growing SMBs.

### The Problem It Solves
Small businesses drown in disconnected data: sales live in POS receipts, expenses sit in bank spreadsheets, inventory is tracked manually in notebooks, and customer lists are trapped in CSV exports. Enterprise BI tools (Tableau, PowerBI) require expensive licenses and data engineering teams. Soho Suite delivers an all-in-one workspace that:
1. **Ingests & Normalizes Data:** Safely parses messy CSV and XLSX spreadsheets (up to 20,000 rows).
2. **Detects Anomalies:** Catches missing values, duplicate rows, and blank headers during staging.
3. **Calculates Real Financial Health:** Computes operating margins, period-over-period sales growth, and a weighted 0–100 **Business Health Score**.
4. **Tracks Everyday Operations:** Manages product catalogs, stock balances with reorder warnings, and categorized expenses.
5. **Enforces Enterprise Security:** Gated by mandatory email verification and strict multi-tenant isolation.

---

## 3. Technology Stack at a Glance

| Tier | Primary Technologies | Key Libraries & Versions |
| :--- | :--- | :--- |
| **Frontend** | React 19, TypeScript, Vite | Tailwind CSS v4, Recharts, Lucide React, Firebase Client SDK 13.2 |
| **Backend** | Java 25, Spring Boot 4.1.1 | Spring Web MVC, Spring Security, Spring Data JPA, Firebase Admin 9.11 |
| **Database** | PostgreSQL 16+ | Flyway 10.x (Migrations V1 through V12), Hibernate ORM |
| **Testing** | JUnit 5, Vitest 5.1.0 | Testcontainers PostgreSQL (124 backend tests), Vitest (52 frontend tests) |
| **DevOps** | Docker (Multi-stage) | Eclipse Temurin 25 JRE, Render Web Service, Cloudflare Pages, Neon |

---

## 4. Suggested Reading Order for Beginners

If you are new to the codebase or learning full-stack software engineering, follow this curated learning path:

```text
[Step 1: Understand the Big Picture]
  └─► 01-project-overview.md
  └─► 02-system-architecture.md
  └─► diagrams/system-architecture.md

[Step 2: Learn How the User Interface Works]
  └─► 03-frontend-architecture.md
  └─► diagrams/frontend.md

[Step 3: Explore the Backend & Security]
  └─► 04-backend-architecture.md
  └─► 07-authentication-and-security.md
  └─► diagrams/backend.md & diagrams/authentication-security.md

[Step 4: Understand the Database & Data Pipelines]
  └─► 05-database-architecture.md
  └─► 09-data-and-analytics.md
  └─► diagrams/database-erd.md & diagrams/data-analytics.md

[Step 5: Master Real-World Workflows & APIs]
  └─► 06-api-reference.md
  └─► 08-business-workflows.md
  └─► diagrams/business-workflows.md

[Step 6: DevOps, Testing & Cloud Operations]
  └─► 10-infrastructure-and-deployment.md
  └─► 11-testing-and-quality.md
  └─► 12-configuration-and-environment.md
  └─► 13-operations-and-troubleshooting.md
  └─► 14-technical-decisions-and-gaps.md
  └─► diagrams/deployment-devops.md & diagrams/operations.md
```

---

## 5. Complete Handbook Navigation

### Core Architectural Modules
1. **[01 — Project Overview](01-project-overview.md):** Mission, problem space, business model, and implemented vs. planned scorecard.
2. **[02 — System Architecture](02-system-architecture.md):** C4 models (Context, Containers, Components) and 4-tier layered architecture.
3. **[03 — Frontend Architecture](03-frontend-architecture.md):** React 19 structure, Vite config, deterministic router (`routes.ts`), design tokens, and Recharts.
4. **[04 — Backend Architecture](04-backend-architecture.md):** Java 25 & Spring Boot modular monolith, security filters, services, and memory-safe parsers.
5. **[05 — Database Architecture](05-database-architecture.md):** PostgreSQL 16 schema, Flyway migrations (V1–V12), constraints, and multi-tenant isolation.
6. **[06 — REST API Reference](06-api-reference.md):** Complete catalog of all endpoints, parameters, DTOs, and error responses.
7. **[07 — Authentication & Security](07-authentication-and-security.md):** Firebase dual-token flow, RS256 token verification, RBAC, and ownership handshakes.
8. **[08 — Business Workflows](08-business-workflows.md):** Eleven end-to-end operational workflows from onboarding to financial exports.
9. **[09 — Data & Analytics](09-data-and-analytics.md):** Ingestion pipelines, schema detection, KPI calculations, and health scoring math.
10. **[10 — Infrastructure & Deployment](10-infrastructure-and-deployment.md):** Production Dockerfile, Render 512MB RAM tuning, and Cloudflare Pages setup.
11. **[11 — Testing & Quality](11-testing-and-quality.md):** Testcontainers PostgreSQL harness (124 backend tests) and Vitest (52 frontend tests).
12. **[12 — Configuration & Environment](12-configuration-and-environment.md):** Complete environment variable dictionary and Render secrets guide.
13. **[13 — Operations & Troubleshooting](13-operations-and-troubleshooting.md):** Operational runbooks for common HTTP errors, CORS blocks, and cold starts.
14. **[14 — Technical Decisions & Gaps](14-technical-decisions-and-gaps.md):** Prioritized architectural audit (Critical, High, Medium, Low) and recorded ADRs.
15. **[15 — Glossary](15-glossary.md):** Plain-language and technical definitions for 25+ core software engineering and financial terms.

---

### Complete Diagrams Catalog (52 Mermaid Diagrams)
All diagrams are rendered using native Mermaid syntax inside Markdown:

* **[diagrams/system-architecture.md](diagrams/system-architecture.md):**
  * Diagram 1: System Context Diagram (C4 Level 1)
  * Diagram 2: Container Diagram (C4 Level 2)
  * Diagram 3: Component Diagram (C4 Level 3)
  * Diagram 4: High-Level Application Architecture (Layered View)
* **[diagrams/frontend.md](diagrams/frontend.md):**
  * Diagram 5: Frontend Component Hierarchy
  * Diagram 6: Frontend Routing and Navigation Diagram
  * Diagram 7: Frontend Authentication & Protected-Route Flow
  * Diagram 8: Frontend-to-Backend API Communication Flow
  * Diagram 9: Frontend State and Data-Loading Flow
* **[diagrams/backend.md](diagrams/backend.md):**
  * Diagram 10: Backend Package & Module Dependency Diagram
  * Diagram 11: Spring Boot Request Lifecycle
  * Diagram 12: Backend Layered Architecture Diagram
  * Diagram 13: Module Interaction Diagram
  * Diagram 14: API Request/Response Sequence Diagram
  * Diagram 15: Error-Handling and Validation Flow
* **[diagrams/authentication-security.md](diagrams/authentication-security.md):**
  * Diagram 16: Firebase Sign-In Sequence Diagram
  * Diagram 17: Authenticated API Request Sequence Diagram
  * Diagram 18: Token Verification & Rejection Flow
  * Diagram 19: Authorization and Business Workspace Ownership Flow
  * Diagram 20: Security Boundary & Trust-Zone Diagram
* **[diagrams/database-erd.md](diagrams/database-erd.md):**
  * Diagram 21: Complete Entity Relationship Diagram (ERD)
  * Diagram 22: Database Ownership & Tenant-Isolation Diagram
  * Diagram 23: Entity Relationships Grouped by Business Domain
  * Diagram 24: Flyway Migration Version History Diagram
* **[diagrams/business-workflows.md](diagrams/business-workflows.md):**
  * Diagram 25: User Registration and Login Workflow
  * Diagram 26: Business/Workspace Creation & Onboarding Workflow
  * Diagram 27: Dataset Upload, Validation & Staging Workflow
  * Diagram 28: Dataset Lifecycle (Confirmation, Ingestion, & Deletion)
  * Diagram 29: Analytics and KPI Calculation Workflow
  * Diagram 30: Dashboard Data-Loading Workflow
  * Diagram 31: Expense Management Workflow
  * Diagram 32: Inventory Management Workflow
  * Diagram 33: Team Invitations and Collaboration Workflow
  * Diagram 34: Activity Logging Workflow (Audit Trail)
  * Diagram 35: Report Generation and CSV Export Workflow
* **[diagrams/data-analytics.md](diagrams/data-analytics.md):**
  * Diagram 36: Data Flow Diagram (DFD Level 0 — Context Level)
  * Diagram 37: Data Flow Diagram (DFD Level 1 — Decomposition)
  * Diagram 38: Dataset Ingestion & In-Memory Pipeline
  * Diagram 39: Analytics Processing & KPI Data Flow
  * Diagram 40: Data Lifecycle & Multi-Tier Persistence Diagram
* **[diagrams/deployment-devops.md](diagrams/deployment-devops.md):**
  * Diagram 41: Production Deployment Architecture
  * Diagram 42: CI/CD Deployment Workflow
  * Diagram 43: Docker Image Build & Deployment Flow
  * Diagram 44: Environment-Variable and Configuration Flow
  * Diagram 45: Local Development Architecture
  * Diagram 46: Production Request Flow (Browser to Database)
  * Diagram 47: Failure & Recovery Flow (Free-Tier Hosting Dynamics)
* **[diagrams/operations.md](diagrams/operations.md):**
  * Diagram 48: Application Startup Lifecycle
  * Diagram 49: Database Migration Execution Flow
  * Diagram 50: Testing Architecture & Test Execution Flow
  * Diagram 51: Logging and Error-Observability Flow
  * Diagram 52: External Service Dependency Diagram
