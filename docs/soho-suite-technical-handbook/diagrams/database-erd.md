# Soho Suite — Database Architecture & ER Diagrams

> **Handbook Section:** Diagrams / Database ERD  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Schema:** PostgreSQL 16+, Flyway Migrations (V1 to V12), Hibernate JPA  

This document contains comprehensive database entity-relationship models, tenant-isolation architectural maps, domain breakdowns, and the version migration genealogy of Soho Suite.

---

## Diagram 21: Complete Entity Relationship Diagram (ERD)

### Beginner Explanation
An Entity Relationship Diagram (ERD) is the blueprint of our database. It shows every table where information is kept (like users, businesses, datasets, inventory, and expenses) and how they connect to one another. For example, one business can have many team members, many uploaded datasets, and many inventory items.

### Technical Explanation
The relational schema reflects all 16 tables defined across Flyway migrations `V1__initial_schema.sql` through `V12__add_business_health_inputs.sql`. Foreign key constraints enforce referential integrity and tenant cascading:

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

---

## Diagram 22: Database Ownership & Tenant-Isolation Diagram

### Beginner Explanation
Soho Suite is a "multi-tenant" application, meaning thousands of different businesses can use the same database without ever seeing each other's private data. This diagram shows how every single piece of information is locked down with a `business_id` key. Even if an attacker guessed another company's dataset ID, the system refuses to show it unless they are a confirmed member of that specific business.

### Technical Explanation
Multi-tenant partitioning is achieved at the application and relational schema level using shared-database, shared-schema tenancy with mandatory foreign key scoping. The diagram illustrates how cross-tenant queries are blocked:

```mermaid
flowchart TD
    subgraph TenantA["Tenant Workspace A (business_id = 1)"]
        BizA["Business A (Retail Store)"]
        MemA["Memberships (Owner: Alice)"]
        DataA["Datasets & Rows (Sales 2026)"]
        InvA["Inventory (150 SKUs)"]
        ExpA["Expenses ($4,200)"]
    end

    subgraph TenantB["Tenant Workspace B (business_id = 2)"]
        BizB["Business B (Coffee Roasters)"]
        MemB["Memberships (Owner: Bob)"]
        DataB["Datasets & Rows (Orders Q1)"]
        InvB["Inventory (40 SKUs)"]
        ExpB["Expenses ($8,900)"]
    end

    subgraph RelationalGuard["Database Tenant Guard (SQL Scope)"]
        QueryA["SELECT * FROM dataset WHERE business_id = 1"]
        QueryB["SELECT * FROM dataset WHERE business_id = 2"]
        LeakAttempt["MALICIOUS CALL: GET /api/businesses/1/datasets/999\n(where 999 belongs to business_id = 2)"]
        GuardAction["Repository Query:\nfindByBusinessIdAndId(1, 999)\nReturns: Empty Optional -> 404 NOT_FOUND"]
    end

    BizA --- MemA
    BizA --- DataA
    BizA --- InvA
    BizA --- ExpA

    BizB --- MemB
    BizB --- DataB
    BizB --- InvB
    BizB --- ExpB

    LeakAttempt --> GuardAction
```

---

## Diagram 23: Entity Relationships Grouped by Business Domain

### Beginner Explanation
To make the database easier to understand, we can group tables into four main neighborhoods:
1. **Organization:** Who the business is and where it is located.
2. **Operations:** Everyday tools like inventory, products, and expenses.
3. **Data & Analytics:** Uploaded spreadsheets and performance calculations.
4. **Governance & Collaboration:** User accounts, invitations, and activity logs.

### Technical Explanation
This domain decomposition illustrates high-cohesion sub-domains within the database schema:

```mermaid
flowchart TD
    subgraph DomainOrg["1. Organization & Tenancy Domain"]
        T_Business["public.business\n(Primary Tenant Anchor)"]
        T_Location["public.business_location\n(Physical / Warehouses)"]
        T_Tax["public.business_tax_registration\n(GST / VAT / EIN)"]
        T_Dept["public.department\n(Internal Divisions)"]
        
        T_Business --> T_Location
        T_Business --> T_Tax
        T_Business --> T_Dept
    end

    subgraph DomainOps["2. Operational Domain"]
        T_InvItem["public.inventory_item\n(SKUs, Costs, Quantities)"]
        T_InvMove["public.inventory_movement\n(Stock Transactions)"]
        T_Expense["public.business_expense\n(Operating Outflows)"]
        
        T_InvItem --> T_InvMove
    end

    subgraph DomainData["3. Data & Analytics Domain"]
        T_Dataset["public.dataset\n(Metadata, Status, Findings)"]
        T_DatasetRow["public.dataset_row\n(JSON Array Rows)"]
        T_Config["public.dataset_analytics_config\n(Column Mappings)"]
        T_Health["public.business_health_input\n(Margin & Burn Targets)"]
        
        T_Dataset --> T_DatasetRow
        T_Dataset --> T_Config
    end

    subgraph DomainGov["4. Governance & Identity Domain"]
        T_Users["public.users\n(Profile & Firebase UID)"]
        T_Member["public.business_membership\n(Role: OWNER, MANAGER, VIEWER)"]
        T_Invite["public.business_invitation\n(Pending Token Invites)"]
        T_Transfer["public.business_ownership_transfer\n(2-Step Handover)"]
        T_Activity["public.business_activity\n(Immutable Audit Log)"]
        
        T_Users --> T_Member
        T_Business --> T_Member
        T_Business --> T_Invite
        T_Business --> T_Transfer
        T_Business --> T_Activity
    end

    T_Business --> DomainOps
    T_Business --> DomainData
```

---

## Diagram 24: Flyway Migration Version History Diagram

### Beginner Explanation
When building an application, you don't create all database tables in one giant step. You evolve the database over time using numbered scripts called "migrations". When the server turns on, Flyway reads this checklist and automatically applies any new updates in order.

### Technical Explanation
The Flyway database migration history (`backend/src/main/resources/db/migration/`) documents the linear evolution of the schema from the baseline schema `V1` to the health input calibration `V12`. Flyway maintains an internal table `public.flyway_schema_history` ensuring migrations are executed idempotently:

```mermaid
flowchart LR
    V1["V1: Initial Schema\n- users, business, location\n- tax registration, department"] --> V2["V2: Relax User Columns\n- Support Firebase OAuth\n- Nullable legacy columns"]
    V2 --> V3["V3: Expand Business Model\n- currency, timezone, slug"]
    V3 --> V4["V4: Lowercase Email Index\n- Case-insensitive uniqueness"]
    V4 --> V5["V5: Dataset Ingestion\n- dataset & dataset_row\n- JSON array row storage"]
    V5 --> V6["V6: Business Memberships\n- Multi-user collaboration\n- OWNER, MANAGER, VIEWER"]
    V6 --> V7["V7: Request Fingerprinting\n- SHA-256 upload hashing\n- Cryptographic idempotency"]
    V7 --> V8["V8: Analytics Config\n- dataset_analytics_config\n- Date, sales, product columns"]
    V8 --> V9["V9: MVP Operations\n- inventory_item & movement\n- business_expense, activity\n- invitations & transfers"]
    V9 --> V10["V10: Single Owner Check\n- Initial owner constraint"]
    V10 --> V11["V11: Exactly One Owner\n- Partial unique index\n- Strict ownership guarantee"]
    V11 --> V12["V12: Health Inputs\n- business_health_input\n- Burn rates & cash reserves"]
```
