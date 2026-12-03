# 06 — REST API Reference & Specification

> **Handbook Module:** 06 / API Reference  
> **Source Commit:** `9043d77` on branch `main`  
> **Base URL:** `${VITE_API_BASE_URL}` (Local: `http://localhost:8080`, Production: `https://<backend>.onrender.com`)  
> **Global Headers Required:** `Authorization: Bearer <FIREBASE_ID_TOKEN>` (for all authenticated endpoints)  

---

## 1. Overview and Protocol Standards

### Level 1 — Beginner Explanation
An API (Application Programming Interface) is like a restaurant menu for the server. It lists every single command or question your web browser can send to the backend—such as "Show me all datasets", "Save this expense", or "Calculate my sales trend". This reference document is the complete dictionary of every command the Soho Suite server understands.

### Level 2 — Technical Explanation
All endpoints conform to RESTful design patterns:
* **Statelessness:** No session affinity or cookies; every request must supply an unexpired, RS256-signed Firebase ID token in the `Authorization: Bearer <TOKEN>` header.
* **Content Types:** Mutative endpoints consume and produce `application/json;charset=UTF-8` (except multipart file uploads and streaming CSV exports).
* **Idempotency:** Mutative operations that accept client retries support the `Idempotency-Key: <UUID>` header.
* **Error Envelope:** Standardized problem details adhering to RFC-7807 (`{"code": "...", "message": "...", "errors": {...}}`).

---

## 2. User & Identity Endpoints (`UserController.java`)

### 2.1 Get Current User Profile
* **HTTP Method:** `GET`
* **Route:** `/api/users/me`
* **Purpose:** Retrieves the authenticated user's profile and database ID. If the user is authenticating for the first time, a user record is lazily provisioned in `public.users`.
* **Authentication:** Required (Valid Firebase Bearer token).
* **Authorization:** Any authenticated user with a verified email.
* **Path / Query Parameters:** None.
* **Request Body:** None.
* **Success Response (200 OK):**
  ```json
  {
    "id": 1,
    "firebaseUid": "FIREBASE_UID_STRING",
    "email": "user@example.com",
    "firstName": "Alex",
    "lastName": "Rivera",
    "phone": "+15551234567"
  }
  ```
* **Error Responses:** 401 Unauthorized (`UNAUTHORIZED`).
* **Implementation:** `UserController.getProfile()`, calling `UserService.getOrCreateProfile()`, mapped to entity `User.java`.

---

### 2.2 Update User Profile
* **HTTP Method:** `PUT`
* **Route:** `/api/users/me`
* **Purpose:** Updates personal contact information (first name, last name, phone).
* **Request Body:**
  ```json
  {
    "firstName": "Alex",
    "lastName": "Rivera",
    "phone": "+15559876543"
  }
  ```
* **Success Response (200 OK):** Updated `UserProfileResponse`.
* **Implementation:** `UserController.updateProfile()`, calling `UserService.updateProfile()`.

---

## 3. Business Workspace Endpoints (`BusinessController.java`)

### 3.1 List Accessible Businesses
* **HTTP Method:** `GET`
* **Route:** `/api/businesses`
* **Purpose:** Lists all business workspaces the authenticated user belongs to.
* **Success Response (200 OK):**
  ```json
  [
    {
      "id": 10,
      "name": "Acme Coffee Roasters",
      "legalName": "Acme Coffee LLC",
      "slug": "acme-coffee-roasters",
      "currency": "USD",
      "timezone": "America/New_York",
      "role": "OWNER"
    }
  ]
  ```

---

### 3.2 Create New Business Workspace
* **HTTP Method:** `POST`
* **Route:** `/api/businesses`
* **Purpose:** Creates a new business tenant and assigns the caller as the initial `OWNER`.
* **Request Body:**
  ```json
  {
    "name": "Acme Coffee Roasters",
    "legalName": "Acme Coffee LLC",
    "industry": "Retail Food & Beverage",
    "currency": "USD",
    "timezone": "America/New_York"
  }
  ```
* **Success Response (201 Created):** `BusinessResponse` containing the assigned `id` and generated unique `slug`.
* **Error Responses:** 400 Bad Request (`VALIDATION_ERROR` if name is blank or currency invalid).

---

### 3.3 Get Business Details
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}`
* **Authorization:** Caller must be a member (`OWNER`, `MANAGER`, `VIEWER`) of `{businessId}`.
* **Success Response (200 OK):** Detailed `BusinessResponse`.

---

### 3.4 Update Business Profile
* **HTTP Method:** `PUT`
* **Route:** `/api/businesses/{businessId}`
* **Authorization:** Restricted to `OWNER` or `MANAGER`.
* **Request Body:** `BusinessRequest` (updated name, legal name, currency, timezone).
* **Success Response (200 OK):** Updated `BusinessResponse`.

---

## 4. Dataset Ingestion Endpoints (`DatasetController.java`)

### 4.1 List Business Datasets
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/datasets`
* **Authorization:** `OWNER`, `MANAGER`, `VIEWER`.
* **Success Response (200 OK):**
  ```json
  [
    {
      "id": 101,
      "name": "Q1 2026 Sales Data",
      "originalFilename": "orders_q1.csv",
      "fileType": "CSV",
      "status": "IMPORTED",
      "rowCount": 1500,
      "columnCount": 12,
      "createdAt": "2026-03-01T12:00:00Z",
      "importedAt": "2026-03-01T12:05:00Z"
    }
  ]
  ```

---

### 4.2 Upload and Stage Dataset
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/datasets`
* **Headers:** `Idempotency-Key: <UUID>` (Required).
* **Content-Type:** `multipart/form-data`
* **Form Fields:**
  * `file`: Multipart file (CSV or XLSX, maximum 5 MB).
  * `name`: Optional display title.
  * `description`: Optional notes.
* **Authorization:** `OWNER` or `MANAGER`.
* **Success Response (201 Created):**
  ```json
  {
    "id": 102,
    "name": "March Sales Report",
    "status": "PENDING_REVIEW",
    "rowCount": 450,
    "columnCount": 6,
    "findings": {
      "missingValuesCount": 3,
      "duplicateRowCount": 0,
      "duplicateHeaders": [],
      "blankHeaders": []
    },
    "columns": [
      { "name": "order_date", "detectedType": "DATE", "missingCount": 0 },
      { "name": "total_price", "detectedType": "NUMBER", "missingCount": 1 }
    ],
    "rows": [
      ["2026-03-01", "ORD-1", "Coffee", "1", "4.50"],
      ["2026-03-01", "ORD-2", "Bagel", "2", "6.00"]
    ]
  }
  ```
* **Error Responses:**
  * 400 Bad Request (`BAD_REQUEST` if file exceeds 5MB or 20,000 rows).
  * 409 Conflict (`IDEMPOTENCY_CONFLICT` if key was already used with a different file).

---

### 4.3 Confirm Staged Dataset Import
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/datasets/{datasetId}/confirm`
* **Purpose:** Validates final column titles, confirms mappings, and transitions status from `PENDING_REVIEW` to `IMPORTED`.
* **Authorization:** `OWNER` or `MANAGER`.
* **Request Body:**
  ```json
  {
    "columnNames": ["Date", "Order_ID", "Product", "Quantity", "Amount"]
  }
  ```
* **Success Response (200 OK):** Updated `DatasetDetailResponse` with `status: "IMPORTED"`.

---

### 4.4 Paginate Stored Dataset Rows
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/datasets/{datasetId}/rows?page=0&size=20`
* **Query Parameters:** `page` (default 0), `size` (bounded between 1 and 100).
* **Success Response (200 OK):**
  ```json
  {
    "page": 0,
    "pageSize": 20,
    "totalRows": 450,
    "rows": [
      ["2026-03-01", "ORD-1", "Coffee", "1", "4.50"]
    ]
  }
  ```

---

## 5. Analytics & Health Score Endpoints (`AnalyticsController.java`)

### 5.1 Get Sales Analytics Overview
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/analytics/overview?from=2026-01-01&to=2026-03-31`
* **Query Parameters:** `from` (ISO LocalDate), `to` (ISO LocalDate).
* **Authorization:** `OWNER`, `MANAGER`, `VIEWER`.
* **Success Response (200 OK):**
  ```json
  {
    "currency": "USD",
    "from": "2026-01-01",
    "to": "2026-03-31",
    "totalSalesAmount": { "status": "AVAILABLE", "value": 45820.50, "currency": "USD" },
    "salesChangePercent": { "status": "AVAILABLE", "value": 14.8 },
    "topProducts": [
      { "productName": "Espresso Roast", "totalSales": 12400.00, "quantity": 820 }
    ],
    "dailyTrends": [
      { "date": "2026-03-01", "salesAmount": 1450.00, "orderCount": 45 }
    ]
  }
  ```

---

### 5.2 Get Business Health Score
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/analytics/health-score?from=2026-01-01&to=2026-03-31`
* **Purpose:** Computes weighted 5-factor operational health rating (0–100).
* **Success Response (200 OK):**
  ```json
  {
    "status": "AVAILABLE",
    "score": 78,
    "currency": "USD",
    "from": "2026-01-01",
    "to": "2026-03-31",
    "components": [
      {
        "name": "profitability",
        "weight": 34,
        "status": "AVAILABLE",
        "score": 82,
        "formula": "clamp(operatingMarginPercent / 55 * 100, 0, 100)",
        "reason": "Operating margin after recorded expenses was 45.10 percent."
      },
      {
        "name": "revenueGrowth",
        "weight": 33,
        "status": "AVAILABLE",
        "score": 65,
        "formula": "clamp(50 + salesChangePercent, 0, 100)",
        "reason": "Sales changed by 14.80 percent."
      },
      {
        "name": "dataFreshness",
        "weight": 33,
        "status": "AVAILABLE",
        "score": 88,
        "formula": "clamp(100 - datasetAgeDays, 0, 100)",
        "reason": "The configured dataset was imported 12 days ago."
      }
    ],
    "interpretation": "The measured business signals are broadly healthy.",
    "limitations": "Automated directional estimate based on imported sales, recorded expenses, and dataset import age."
  }
  ```

---

## 6. Inventory & Expense Endpoints

### 6.1 List Inventory Items
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/inventory?page=0&size=20`
* **Success Response (200 OK):** Paginated catalog of items with `currentStock`, `reorderLevel`, and `unitCost`.

### 6.2 Record Inventory Movement
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/inventory/{itemId}/movement`
* **Request Body:**
  ```json
  {
    "movementType": "IN",
    "quantity": 50,
    "referenceId": "PO-9921"
  }
  ```
* **Success Response (200 OK):** Updated item balance and recorded movement row.

### 6.3 Log Business Expense
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/expenses`
* **Request Body:**
  ```json
  {
    "amount": 450.00,
    "currency": "USD",
    "category": "UTILITIES",
    "expenseDate": "2026-03-01",
    "description": "Internet & Telephony"
  }
  ```
* **Success Response (201 Created):** Stored expense DTO.

---

## 7. Collaboration & Ownership Endpoints

### 7.1 Issue Team Invitation
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/invitations`
* **Authorization:** `OWNER` or `MANAGER`.
* **Request Body:** `{"email": "manager@example.com", "role": "MANAGER"}`
* **Success Response (201 Created):** Invitation DTO containing secure invite token.

### 7.2 Accept Team Invitation
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/invitations/accept`
* **Request Body:** `{"token": "INVITATION_TOKEN_UUID"}`
* **Success Response (200 OK):** Joined business confirmation.

### 7.3 Initiate Ownership Transfer
* **HTTP Method:** `POST`
* **Route:** `/api/businesses/{businessId}/ownership-transfer`
* **Authorization:** Strictly restricted to the active `OWNER`.
* **Request Body:** `{"targetUserId": 4}`
* **Success Response (201 Created):** 2-step ownership transfer token.

---

## 8. Activity & Export Endpoints

### 8.1 Fetch Activity Audit Log
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/activity?page=0&size=20`
* **Success Response (200 OK):** Paginated list of immutable activity events.

### 8.2 Export Financial Summary CSV
* **HTTP Method:** `GET`
* **Route:** `/api/businesses/{businessId}/reports/summary?from=2026-01-01&to=2026-03-31`
* **Response:** Streaming CSV file (`Content-Type: text/csv;charset=UTF-8`, `Content-Disposition: attachment; filename="..."`).

---

*Continue reading:* [07 — Authentication and Security](07-authentication-and-security.md)
