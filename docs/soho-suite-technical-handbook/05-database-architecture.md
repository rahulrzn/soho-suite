# 05 — Database Architecture & Schema Reference

> **Handbook Module:** 05 / Database Architecture  
> **Source Commit:** `9043d77` on branch `main`  
> **Migration Root:** `backend/src/main/resources/db/migration/`  
> **Related Diagrams:** [Database Architecture & ER Diagrams](diagrams/database-erd.md) (Diagrams 21 to 24)  

---

## 1. Overview and Relational Strategy

### Level 1 — Beginner Explanation
The database is Soho Suite's long-term memory. It uses PostgreSQL, one of the most reliable and trusted relational databases in the world. Instead of letting software developers create tables randomly on the fly, Soho Suite uses numbered migration scripts (like building blueprints). Every table is organized around the concept of a "business workspace"—meaning that your company's data is safely locked and tagged so no other business can ever access it.

### Level 2 — Technical Explanation
Soho Suite uses **PostgreSQL 16+** managed through **Flyway 10.x**. Hibernate's dynamic schema generation is explicitly disabled in production (`spring.jpa.hibernate.ddl-auto=none`). Flyway applies migrations sequentially from `V1__initial_schema.sql` through `V12__add_business_health_inputs.sql`. The schema enforces strict ACID compliance, foreign key cascades, partial unique indexes, check constraints, and JSON storage for unstructured dataset cells.

---

## 2. Flyway Migration Version Genealogy

*Diagram reference:* [Diagram 24 in diagrams/database-erd.md](diagrams/database-erd.md#diagram-24-flyway-migration-version-history-diagram)

| Version | Script Name | Domain | Primary Purpose & Structural Changes |
| :--- | :--- | :--- | :--- |
| **V1** | `V1__initial_schema.sql` | Core Tenancy | Creates initial baseline tables: `users`, `business`, `business_location`, `business_tax_registration`, and `department`. |
| **V2** | `V2__relax_legacy_user_columns.sql` | Identity | Relaxes non-null constraints on legacy user profile fields to support frictionless Firebase OAuth sign-in. |
| **V3** | `V3__expand_business_model.sql` | Workspace | Adds business profile fields: `slug` (unique), `currency` (default USD), `timezone`, and `industry`. |
| **V4** | `V4__enforce_case_insensitive_user_email_uniqueness.sql` | Security | Adds a functional unique B-Tree index on `LOWER(email)` in `public.users` to prevent email collision attacks. |
| **V5** | `V5__add_dataset_imports.sql` | Data Ingestion | Creates `public.dataset` and `public.dataset_row` with JSON text array storage, foreign keys, and indexes. |
| **V6** | `V6__add_business_memberships.sql` | Collaboration | Introduces `public.business_membership` linking `users` to `business` with roles (`OWNER`, `MANAGER`, `VIEWER`). |
| **V7** | `V7__add_dataset_request_fingerprint.sql` | Ingestion Safety | Adds `request_fingerprint` (SHA-256) to `public.dataset` to reject idempotency key reuse with different files. |
| **V8** | `V8__create_dataset_analytics_config.sql` | Analytics | Creates `public.dataset_analytics_config` to store column mapping definitions (date, sales, product, quantity). |
| **V9** | `V9__add_mvp_operations.sql` | Operations | Creates `inventory_item`, `inventory_movement`, `business_expense`, `business_activity`, invitations, and transfers. |
| **V10** | `V10__enforce_single_business_owner.sql` | Governance | Initial constraint ensuring a business cannot have duplicate active owners. |
| **V11** | `V11__enforce_exactly_one_business_owner.sql` | Governance | Implements a partial unique index on `business_membership` guaranteeing **exactly one active OWNER** per business. |
| **V12** | `V12__add_business_health_inputs.sql` | Health Engine | Creates `public.business_health_input` for calibrating target operating margins, cash reserves, and monthly burn. |

---

## 3. Comprehensive Database Schema & Tables

*Diagram reference:* [Diagram 21 in diagrams/database-erd.md](diagrams/database-erd.md#diagram-21-complete-entity-relationship-diagram-erd)

### 3.1 `public.users`
Stores user profile information synchronized from Firebase Authentication.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `firebase_uid` (`varchar(128)`, NOT NULL, UNIQUE)
  * `email` (`varchar(255)`, NOT NULL, UNIQUE via `idx_users_email_lower`)
  * `first_name` (`varchar(100)`, NULL)
  * `last_name` (`varchar(100)`, NULL)
  * `phone` (`varchar(30)`, NULL)
  * `created_at` (`timestamp with time zone`, NOT NULL)
* **Indexes:** `idx_users_firebase_uid`, `idx_users_email_lower` (unique expression `LOWER(email)`).

---

### 3.2 `public.business`
The primary multi-tenant root entity. Every operational table references this record.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `name` (`varchar(255)`, NOT NULL)
  * `legal_name` (`varchar(255)`, NULL)
  * `slug` (`varchar(100)`, NOT NULL, UNIQUE)
  * `industry` (`varchar(100)`, NULL)
  * `currency` (`varchar(3)`, NOT NULL, DEFAULT 'USD')
  * `timezone` (`varchar(100)`, NOT NULL, DEFAULT 'UTC')
  * `created_at` (`timestamp with time zone`, NOT NULL)
* **Indexes:** `idx_business_slug` (unique).

---

### 3.3 `public.business_membership`
Maps users to businesses with explicit Role-Based Access Control (RBAC).
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `user_id` (`bigint`, NOT NULL, FK -> `users.id` ON DELETE CASCADE)
  * `role` (`varchar(20)`, NOT NULL, CHECK `role IN ('OWNER', 'MANAGER', 'VIEWER')`)
  * `joined_at` (`timestamp with time zone`, NOT NULL)
* **Constraints & Indexes:**
  * `uq_business_membership_business_user` (UNIQUE on `business_id, user_id`): Prevents duplicate memberships for the same user in a business.
  * `uq_business_single_owner` (PARTIAL UNIQUE INDEX on `business_id WHERE role = 'OWNER'`): Mathematically guarantees that a business can have **at most one active OWNER** at any time.

---

### 3.4 `public.dataset`
Stores metadata, ingestion findings, and review state for uploaded spreadsheets.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `name` (`varchar(255)`, NOT NULL)
  * `original_filename` (`varchar(255)`, NOT NULL)
  * `file_type` (`varchar(10)`, NOT NULL, CHECK `file_type IN ('CSV', 'XLSX')`)
  * `status` (`varchar(30)`, NOT NULL, CHECK `status IN ('PENDING_REVIEW', 'IMPORTED', 'REJECTED')`)
  * `row_count` (`integer`, NOT NULL)
  * `column_count` (`integer`, NOT NULL)
  * `idempotency_key` (`varchar(64)`, NOT NULL)
  * `request_fingerprint` (`varchar(64)`, NULL) — SHA-256 hash of original upload bytes.
  * `columns_metadata` (`text` / JSONB) — Column headers, detected data types, null counts.
  * `findings` (`text` / JSONB) — Quality anomalies (duplicate rows, blank headers).
  * `created_at` (`timestamp with time zone`, NOT NULL)
  * `imported_at` (`timestamp with time zone`, NULL)
* **Constraints & Indexes:**
  * `uq_dataset_business_idempotency` (UNIQUE on `business_id, idempotency_key`): Prevents duplicate uploads across network retries.

---

### 3.5 `public.dataset_row`
Stores parsed row cell contents as JSON arrays without requiring dynamic relational table generation.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `dataset_id` (`bigint`, NOT NULL, FK -> `dataset.id` ON DELETE CASCADE)
  * `row_index` (`integer`, NOT NULL)
  * `row_data` (`text`, NOT NULL) — JSON array format: `["2026-03-01", "INV-101", "Coffee", "4", "18.50"]`.
* **Indexes:** `idx_dataset_row_lookup` on `(dataset_id, row_index)` for bounded range pagination.

---

### 3.6 `public.dataset_analytics_config`
Maps arbitrary dataset column indexes to standardized business intelligence concepts.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `dataset_id` (`bigint`, NOT NULL, FK -> `dataset.id` ON DELETE CASCADE)
  * `date_column` (`varchar(100)`, NOT NULL)
  * `sales_column` (`varchar(100)`, NOT NULL)
  * `product_column` (`varchar(100)`, NULL)
  * `quantity_column` (`varchar(100)`, NULL)
  * `updated_at` (`timestamp with time zone`, NOT NULL)
* **Constraints:** UNIQUE on `(business_id, dataset_id)`.

---

### 3.7 `public.inventory_item` & `public.inventory_movement`
Tracks physical products, unit economics, reorder thresholds, and immutable movement audits.
* **`inventory_item` Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `sku` (`varchar(100)`, NOT NULL)
  * `name` (`varchar(255)`, NOT NULL)
  * `current_stock` (`numeric(15, 4)`, NOT NULL, DEFAULT 0)
  * `reorder_level` (`numeric(15, 4)`, NOT NULL, DEFAULT 0)
  * `unit_cost` (`numeric(15, 4)`, NOT NULL, DEFAULT 0)
  * `unit_price` (`numeric(15, 4)`, NOT NULL, DEFAULT 0)
  * `status` (`varchar(20)`, NOT NULL, CHECK `status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED')`)
* **Constraints:** UNIQUE on `(business_id, sku)`.

* **`inventory_movement` Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `inventory_item_id` (`bigint`, NOT NULL, FK -> `inventory_item.id` ON DELETE CASCADE)
  * `movement_type` (`varchar(20)`, NOT NULL, CHECK `movement_type IN ('IN', 'OUT', 'ADJUSTMENT', 'SALE', 'RETURN')`)
  * `quantity` (`numeric(15, 4)`, NOT NULL)
  * `balance_after` (`numeric(15, 4)`, NOT NULL)
  * `reference_id` (`varchar(100)`, NULL)
  * `created_at` (`timestamp with time zone`, NOT NULL)

---

### 3.8 `public.business_expense`
Records operational cost outflows for true operating margin computation.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `expense_date` (`date`, NOT NULL)
  * `amount` (`numeric(15, 4)`, NOT NULL, CHECK `amount > 0`)
  * `currency` (`varchar(3)`, NOT NULL)
  * `category` (`varchar(50)`, NOT NULL)
  * `description` (`varchar(255)`, NULL)
  * `created_at` (`timestamp with time zone`, NOT NULL)
* **Indexes:** `idx_expense_biz_date` on `(business_id, expense_date)`.

---

### 3.9 `public.business_activity`
Append-only audit trail logging administrative and operational actions.
* **Columns:**
  * `id` (`bigint`, PK, generated identity)
  * `business_id` (`bigint`, NOT NULL, FK -> `business.id` ON DELETE CASCADE)
  * `actor_firebase_uid` (`varchar(128)`, NOT NULL)
  * `action` (`varchar(50)`, NOT NULL) — e.g. `DATASET_UPLOADED`, `STOCK_ADJUSTED`, `EXPENSE_LOGGED`.
  * `entity_type` (`varchar(50)`, NOT NULL)
  * `entity_id` (`varchar(100)`, NOT NULL)
  * `details` (`text`, NULL)
  * `occurred_at` (`timestamp with time zone`, NOT NULL)
* **Indexes:** `idx_activity_biz_time` on `(business_id, occurred_at DESC)`.

---

## 4. Multi-Tenant Isolation Verification & Risks

*Diagram reference:* [Diagram 22 in diagrams/database-erd.md](diagrams/database-erd.md#diagram-22-database-ownership--tenant-isolation-diagram)

### Verification
1. **Repository Queries:** All Spring Data JPA repositories execute derived or native queries strictly filtered by `business_id`. For example:
   ```java
   Optional<InventoryItem> findByBusinessIdAndId(Long businessId, Long id);
   ```
2. **Foreign Key Cascade Safety:** Deleting a business automatically purges all child datasets, dataset rows, inventory items, movements, and expenses via database-level `ON DELETE CASCADE`.

### JPA Mapping vs. Flyway Migration Discrepancy Analysis
* **JSON Mapping:** `public.dataset.columns_metadata` and `public.dataset_row.row_data` are persisted as PostgreSQL `text` columns containing serialized JSON strings. In Java entities, these are handled via Jackson serialization rather than native Hibernate `@Type(JsonBinaryType.class)`. This ensures seamless compatibility across H2 in-memory test databases and PostgreSQL without requiring vendor-specific JSON extensions.

---

*Continue reading:* [06 — API Reference](06-api-reference.md)
