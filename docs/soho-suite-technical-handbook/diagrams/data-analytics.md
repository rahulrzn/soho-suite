# Soho Suite — Data & Analytics Diagrams

> **Handbook Section:** Diagrams / Data & Analytics  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Components:** Dataset Ingestion, Schema Detection, KPI Engine, Data Flow Models  

This document illustrates the data engineering, transformation pipelines, data flow diagrams (DFD Level 0 & Level 1), and lifecycle persistence within Soho Suite.

---

## Diagram 36: Data Flow Diagram (DFD Level 0 — Context Level)

### Beginner Explanation
A Level 0 Data Flow Diagram shows the entire platform as a single central box, illustrating the main streams of data that enter from the outside world (like uploaded files and user inputs) and the resulting outputs (like sales charts, health gauges, and exported spreadsheets).

### Technical Explanation
The DFD Level 0 diagram models the boundary between external entities (Users, Firebase, External CSV/XLSX Files) and the Soho Suite processing system:

```mermaid
flowchart LR
    User["Business User / Owner"]
    Firebase["Firebase Auth Service"]
    Files["Spreadsheet Files (CSV / XLSX)"]
    
    System(("Soho Suite Platform\n(Single Boundary)"))
    
    Storage[("PostgreSQL Database Storage")]

    User -->|1. Authentication Credentials| System
    System -->|2. Verify Token| Firebase
    Firebase -->|3. Identity Claims| System
    
    Files -->|4. Raw Multipart Upload| System
    User -->|5. Expense & Inventory Data| System
    
    System -->|6. Stored Records & JSON Rows| Storage
    Storage -->|7. Query Results & Aggregates| System
    
    System -->|8. Visual Dashboards & KPI Telemetry| User
    System -->|9. Exported CSV Reports| User
```

---

## Diagram 37: Data Flow Diagram (DFD Level 1 — Decomposition)

### Beginner Explanation
Now we open up the central box to see the four main internal data engines:
1. The **Security Process** checks your badge.
2. The **Dataset Processor** parses and verifies your spreadsheets.
3. The **Analytics Engine** computes revenue, order counts, and health scores.
4. The **Operations Engine** manages inventory items and operating expenses.

### Technical Explanation
The DFD Level 1 decomposes the system into functional data processes (numbered 1.0 through 4.0), identifying data stores (`D1` through `D4`) and intermediate data flows:

```mermaid
flowchart TD
    User["User Client"]
    Files["CSV / XLSX Files"]
    
    subgraph Processes["System Processes"]
        P1["1.0 Authentication & Session Management"]
        P2["2.0 Dataset Parsing & Staging"]
        P3["3.0 Analytics & Health Computation"]
        P4["4.0 Operational Ledger & Inventory"]
    end

    subgraph DataStores["Data Stores"]
        D1[("D1: Users & Memberships")]
        D2[("D2: Datasets & Row JSON")]
        D3[("D3: Inventory & Movements")]
        D4[("D4: Operating Expenses")]
    end

    User -->|Auth Tokens| P1
    P1 -->|Sync Profiles| D1
    
    Files -->|Upload Stream| P2
    P2 -->|Save Staged Rows| D2
    User -->|Confirm Column Mappings| P2
    
    D2 -->|Read Sales Rows| P3
    D4 -->|Read Outflows| P3
    P3 -->|Telemetry & Health Score| User
    
    User -->|Log Item / Stock Movement| P4
    P4 -->|Update Balances| D3
    User -->|Record Outflow| P4
    P4 -->|Save Expenses| D4
```

---

## Diagram 38: Dataset Ingestion & In-Memory Pipeline

### Beginner Explanation
When an owner uploads a 10,000-row file, how does Soho Suite process it without crashing the small cloud server? It reads the file row-by-row in a lightweight stream. It validates the file limits (max 5MB, max 20,000 rows), stores cell values as clean text, and saves the first 100 rows in the database for instant previewing.

### Technical Explanation
The ingestion pipeline in `DatasetFileParser.java` and `DatasetService.java` is optimized for memory safety under Render's 512 MB memory boundary:

```mermaid
flowchart TD
    File["Incoming File Stream (CSV / XLSX)"] --> SafetyCheck{"Validation Filters:\n- Content length <= 5MB\n- MIME type check\n- XLSX Zip-bomb guard (Max 2,000 entries / 40MB)"}
    
    SafetyCheck -->|Rejected| Err["Throw 400 BAD_REQUEST"]
    SafetyCheck -->|Passed| ParserBranch{"Determine Format"}
    
    ParserBranch -->|CSV| CSVParser["Java UTF-8 BufferedReader\n- Stream line by line\n- Detect delimiters (comma, semicolon, tab)"]
    ParserBranch -->|XLSX| XMLParser["Safe XML SAX Reader\n- DTD / External Entities Disabled\n- Reads first sheet only\n- Evaluates cached formula values"]
    
    CSVParser --> RowProcessor["Row & Column Processor"]
    XMLParser --> RowProcessor
    
    RowProcessor --> Inspect["Data Quality Inspector:\n1. Detect blank or duplicate header titles\n2. Count empty cells per column\n3. Infer column types: TEXT, NUMBER, DATE\n4. Detect duplicate data rows"]
    
    Inspect --> ChunkStore["Database Staging:\n- Save Metadata (findings, column count, row count)\n- Save preview rows to public.dataset_row as JSON string arrays\n- Mark Status = 'PENDING_REVIEW'"]
```

---

## Diagram 39: Analytics Processing & KPI Data Flow

### Beginner Explanation
This diagram traces how raw transaction rows turn into the colorful charts on your screen. It shows how the analytics engine extracts the date, price, and product name from your confirmed spreadsheet, runs it through the Sales Metrics Calculator, and outputs total revenue, sales growth percentages, and top products.

### Technical Explanation
The analytical transformation flow executed in `AnalyticsService.java`:

```mermaid
flowchart LR
    subgraph Inputs["1. Raw Ingestion"]
        Rows["public.dataset_row\n(JSON Array: ['2026-03-01', 'INV-101', 'Widget', '4', '19.99'])"]
        Config["public.dataset_analytics_config\n(date_col: 0, product_col: 2, quantity_col: 3, sales_col: 4)"]
    end

    subgraph Transformation["2. Parsing & Normalization"]
        Mapper["Extract & Cast Cells:\n- date: LocalDate.parse('2026-03-01')\n- product: 'Widget'\n- qty: Integer.valueOf(4)\n- sales: BigDecimal.valueOf(79.96)"]
        FilterWindow["Filter by Date Range:\nstartDate <= date <= endDate"]
    end

    subgraph Computation["3. Aggregation Engines"]
        SalesCalc["SalesMetricsCalculator:\n- totalRevenue: sum(sales)\n- orderVolume: count(rows)\n- avgOrderValue: totalRevenue / orderVolume\n- topProducts: group product sum(sales) desc"]
        TrendCalc["Group by Day / Month:\nConstruct chronological SalesTrendPoint list"]
    end

    subgraph Output["4. Presentation DTO"]
        OverviewDTO["AnalyticsOverviewResponse\n- totalSalesAmount (MetricResult)\n- salesChangePercent (MetricResult)\n- topProducts (List<ProductPerformance>)\n- trends (List<SalesTrendPoint>)"]
    end

    Rows --> Mapper
    Config --> Mapper
    Mapper --> FilterWindow
    FilterWindow --> SalesCalc
    FilterWindow --> TrendCalc
    SalesCalc --> OverviewDTO
    TrendCalc --> OverviewDTO
```

---

## Diagram 40: Data Lifecycle & Multi-Tier Persistence Diagram

### Beginner Explanation
Data changes over time. When data first arrives, it is "Transient" (in the server's memory). Once checked, it becomes "Staged" (in review). When confirmed, it becomes "Active" (used for analytics). Later, if superseded or deleted, it is safely purged from the database.

### Technical Explanation
This diagram depicts the persistence tiers and lifecycle transitions of business data within Soho Suite:

```mermaid
stateDiagram-v2
    [*] --> IngestMemory: Upload Initiated (Multipart Stream)
    
    state IngestMemory {
        StreamValidation: Parse in Heap Buffer (<5MB)
        Fingerprint: Compute SHA-256 Checksum
    }
    
    IngestMemory --> StagedStorage: Ingestion Successful
    
    state StagedStorage {
        TableDataset: public.dataset (status = PENDING_REVIEW)
        TableRows: public.dataset_row (first 100 rows preview)
    }
    
    StagedStorage --> OperationalStorage: User Confirms Schema Mapping
    
    state OperationalStorage {
        ActiveDataset: public.dataset (status = IMPORTED)
        AnalyticsMapping: public.dataset_analytics_config (mapped columns)
        AnalyticsCache: Real-time queries for sales telemetry
    }
    
    StagedStorage --> Purged: Conflict, Rejection, or Error
    OperationalStorage --> Purged: Owner explicitly deletes dataset
    
    state Purged {
        CascadeDelete: Delete rows from dataset_row, analytics_config, and dataset
        AuditRecord: Log DATASET_DELETED in business_activity
    }
    
    Purged --> [*]
```

> [!NOTE]
> **Architectural Clarity Regarding Databricks / Delta Lake / PySpark:**  
> A detailed inspection of the current local codebase confirms that **no Databricks, PySpark, or Delta Lake libraries are compiled or executed** in the live production application. All analytics and data parsing are performed natively inside the Spring Boot Java 25 runtime and PostgreSQL relational tables. Any reference to Lakehouse or Bronze-Silver-Gold pipelines represents separate, experimental, or future architectural roadmaps, not live runtime dependencies.
