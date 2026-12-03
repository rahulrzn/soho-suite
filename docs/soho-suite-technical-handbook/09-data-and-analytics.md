# 09 — Data & Analytics Engineering

> **Handbook Module:** 09 / Data & Analytics  
> **Source Commit:** `9043d77` on branch `main`  
> **Source Root:** `backend/src/main/java/com/sohosuite/backend/dataset/` & `analytics/`  
> **Related Diagrams:** [Data & Analytics Diagrams](diagrams/data-analytics.md) (Diagrams 36 to 40)  

---

## 1. Overview and Core Capabilities

### Level 1 — Beginner Explanation
Data is the lifeblood of any business, but most small business data is messy. Dates are written in different formats (like "03/01/2026" vs "March 1st"), prices sometimes have currency symbols mixed in, and headers are occasionally blank. 
Soho Suite acts like an expert data assistant:
1. It cleans and normalizes your spreadsheets safely in memory.
2. It detects problems before they cause calculation errors.
3. It maps columns to business concepts (like "Order Date", "Item Name", and "Sale Price").
4. It computes clear business metrics like total revenue, growth rates, and an overall Business Health Score.

### Level 2 — Technical Explanation
The data engine is implemented in Java 25 as a lightweight, memory-efficient pipeline operating under strict cloud cgroup memory bounds. Rather than incurring the memory and infrastructure cost of enterprise data warehouses (Snowflake, Databricks), Soho Suite executes in-memory stream parsing and relational PostgreSQL transformations.

---

## 2. Ingestion Pipeline & File Constraints

*Diagram reference:* [Diagram 38 in diagrams/data-analytics.md](diagrams/data-analytics.md#diagram-38-dataset-ingestion--in-memory-pipeline)

### 2.1 File Safeguards & Resource Limits
Managed in `application.properties` and `DatasetFileParser.java`:
* **Maximum File Size:** 5,242,880 bytes (5 MiB).
* **Maximum Row Count:** 20,000 rows.
* **Maximum Column Count:** 100 columns.
* **XLSX Expansion Limits:** Maximum 2,000 ZIP archive entries and 40 MiB expanded XML content to defeat ZIP-bomb Denial of Service (DoS) attacks.
* **XML Security:** DTD validation and XML External Entities (XXE) are explicitly disabled:
  ```java
  XMLInputFactory factory = XMLInputFactory.newFactory();
  factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
  factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
  ```

### 2.2 Schema & Quality Anomaly Detection
During the initial parse pass, `DatasetFileParser.java` inspects cells and populates a structured data quality report:
1. **Header Inspection:** Identifies blank column titles and flags duplicate column names (e.g. two columns named "Total").
2. **Missing Value Tracking:** Counts empty or null cells for every column.
3. **Type Inference:** Analyzes cell patterns across rows to infer data types:
   * **`DATE`:** Evaluates ISO (`yyyy-MM-dd`), US (`MM/dd/yyyy`), and European (`dd/MM/yyyy`) date formats.
   * **`NUMBER`:** Strips formatting (commas, currency symbols) and verifies valid decimal representations.
   * **`TEXT`:** Default fallback for alphanumeric strings.
4. **Row Duplication:** Computes hash fingerprints per row to alert owners to accidental copy-paste duplicates.

---

## 3. Data Flow Models (DFD Level 0 & Level 1)

*Diagram reference:* [Diagram 36 & 37 in diagrams/data-analytics.md](diagrams/data-analytics.md#diagram-36-data-flow-diagram-dfd-level-0--context-level)

The information flow moves through five sequential processing stages:

```text
RAW SPREADSHEET (CSV/XLSX)
  │
  ▼
[1. COLLECT & VALIDATE]  ──> Enforce 5MB limit & cryptographic SHA-256 idempotency
  │
  ▼
[2. CLEAN & INSPECT]     ──> In-memory SAX / UTF-8 stream, find missing values & infer types
  │
  ▼
[3. STAGE & REVIEW]      ──> Persist JSON rows in public.dataset_row (status: PENDING_REVIEW)
  │
  ▼
[4. MAP & CONFIRM]       ──> Owner approves column names; status transitions to IMPORTED
  │
  ▼
[5. MODEL & TELEMETRY]   ──> SalesMetricsCalculator & HealthScoreCalculator output live KPIs
```

---

## 4. Sales Metrics & Telemetry Engine

*Diagram reference:* [Diagram 39 in diagrams/data-analytics.md](diagrams/data-analytics.md#diagram-39-analytics-processing--kpi-data-flow)

Implemented in `SalesMetricsCalculator.java`, this purely functional, side-effect-free calculator takes active imported dataset rows and produces core business KPIs:

1. **Total Sales Amount:**
   $$\text{Total Sales} = \sum_{i=1}^{n} \text{Row Sales Amount}_i \quad \text{where } \text{OrderDate}_i \in [\text{from}, \text{to}]$$
2. **Order Volume:** Total count of distinct orders or transactions within the selected window.
3. **Average Order Value (AOV):**
   $$\text{AOV} = \frac{\text{Total Sales Amount}}{\text{Total Order Count}}$$
4. **Top Products Ranking:** Groups rows by `product_name`, sums sales volume and revenue, and returns the top 5 ranking items.
5. **Period-over-Period Growth:** Compares revenue in the current window against an equal preceding timeframe:
   $$\text{Sales Change } \% = \left(\frac{\text{Current Period Sales} - \text{Prior Period Sales}}{\text{Prior Period Sales}}\right) \times 100$$

---

## 5. Business Health Score Algorithm

Implemented in `HealthScoreCalculator.java`:

### 5.1 The 5 Evaluated Dimensions

| Factor | Evaluated Metric | Benchmark Target | Mathematical Formula |
| :--- | :--- | :--- | :--- |
| **1. Profitability** | Operating Profit Margin | 55% Operating Margin | $\text{clamp}\left(\frac{\text{Operating Margin } \%}{55} \times 100, 0, 100\right)$ |
| **2. Revenue Growth** | Period Sales Change | Baseline 50 at 0% growth | $\text{clamp}\left(50 + \text{Sales Change } \%, 0, 100\right)$ |
| **3. Cash Flow** | Cash Runway | 6 Months Reserve | Modeled from recorded cash reserves vs monthly burn |
| **4. Inventory Turnover**| Velocity of Stock | Industry Average | $\frac{\text{Cost of Goods Sold}}{\text{Average Inventory Value}}$ |
| **5. Data Freshness** | Dataset Recency | 100-Day Scale | $\text{clamp}\left(100 - \text{Dataset Age in Days}, 0, 100\right)$ |

### 5.2 Factor Gating & Integrity Rules
* **Minimum Factor Requirement:** A valid overall score is generated **only when at least 3 of the 5 factors can be calculated**. If fewer than 3 factors have sufficient data (e.g., sales are present but no expenses are logged), the system outputs `status: "INSUFFICIENT_DATA"`.
* **Equal Weight Distribution:** Available factors are weighted equally ($100 / |A|$), with remainder points assigned to the primary factor.
* **Limitations Disclosure:** Every response includes an explicit legal disclaimer stating that the score is an automated directional estimate and not an audited credit rating or investment certification.

---

## 6. Architectural Clarification: Databricks / PySpark / Delta Lake

> [!IMPORTANT]
> **Factual Audit Finding:**  
> A rigorous code inspection confirms that **no Databricks, PySpark, Delta Lake, or Lakehouse code is present or executed in Soho Suite**. All data processing is performed natively within the Spring Boot Java 25 runtime and PostgreSQL.  
> 
> References to Delta Lake or Medallion (Bronze/Silver/Gold) architectures in design documentation represent **exploratory future architectural concepts**, not live runtime dependencies. They must not be treated as deployed production infrastructure.

---

*Continue reading:* [10 — Infrastructure and Deployment](10-infrastructure-and-deployment.md)
