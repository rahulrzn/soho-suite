# 03 — Frontend Architecture & UI Engineering

> **Handbook Module:** 03 / Frontend Architecture  
> **Source Commit:** `9043d77` on branch `main`  
> **Source Root:** `frontend/`  
> **Related Diagrams:** [Frontend Architecture Diagrams](diagrams/frontend.md) (Diagrams 5 to 9)  

---

## 1. Overview and Technology Stack

### Level 1 — Beginner Explanation
The frontend of Soho Suite is the visual website that business owners interact with on their screen. It is built as a Single Page Application (SPA), meaning that clicking between pages feels instant because the browser never needs to refresh or reload the entire website. The design is sleek, modern, and dark-themed, designed specifically to reduce eye strain when business owners review long spreadsheets and financial numbers.

### Level 2 — Technical Explanation
The frontend is built using **React 19.2.8** and **TypeScript 6.0.2**, bundled with **Vite 8.3.0**. Styling is implemented with the latest **Tailwind CSS v4.3.4** utilizing CSS design tokens (`frontend/src/styles/tokens.css`). Data telemetry and financial trends are rendered declaratively using **Recharts 2.15.4**, while vector iconography is powered by **Lucide React 0.575.0**.

---

## 2. Directory Structure & Organization

```text
frontend/
├── package.json               # Dependencies & build scripts (Vite, React 19, Vitest)
├── vite.config.ts             # Vite configuration with local proxy to localhost:8080
├── tsconfig.json              # TypeScript compiler configuration
├── public/                    # Static assets & favicons
└── src/
    ├── main.tsx               # Application bootstrap entry point
    ├── App.tsx                # Legacy wrapper / root coordinator
    ├── firebase.ts            # Firebase Client SDK initialization
    ├── index.css              # Global styles and Tailwind v4 imports
    ├── api/                   # API client layer, models, and HTTP transport
    │   ├── apiConfig.ts       # Base URL resolution & validation
    │   ├── apiTransport.ts    # Fetch wrapper with Bearer token injection
    │   ├── apiClient.ts       # Raw HTTP client for integration tools
    │   ├── models.ts          # TypeScript interfaces matching backend DTOs
    │   ├── businessApi.ts     # Workspaces & membership calls
    │   ├── datasetApi.ts      # Multipart upload & schema review
    │   ├── analyticsApi.ts    # Overview telemetry & health score
    │   ├── inventoryApi.ts    # Items & stock movements
    │   ├── expenseApi.ts      # Expense ledger & spend tracking
    │   ├── activityApi.ts     # Audit trail fetching
    │   └── exportApi.ts       # CSV download triggers
    ├── app/                   # Routing, layout shell, and global context
    │   ├── App.tsx            # Primary authenticated shell coordinator
    │   ├── routes.ts          # Declarative router & route matching logic
    │   ├── navigation.tsx     # Navigation links & active state helpers
    │   └── WorkspaceContext.tsx # Active business & membership provider
    ├── auth/                  # Authentication service & token getters
    │   └── authService.ts     # Firebase sign-in, sign-up, and token observer
    ├── features/              # Feature page components
    │   ├── OverviewPage.tsx   # Dashboard KPIs, health gauge, recent events
    │   ├── DatasetPage.tsx    # File dropzone, dataset table, status badges
    │   ├── DatasetDetailPage.tsx # Schema review, column mapper, data preview
    │   ├── AnalyticsPage.tsx  # Sales trends (Recharts), top products, margins
    │   ├── InventoryPage.tsx  # Stock catalog, reorder levels, movements
    │   ├── ExpensesPage.tsx   # Spend ledger, category chart, outflow modal
    │   ├── TeamPage.tsx       # Member list, role editor, invite creator
    │   ├── ReportsPage.tsx    # Financial summary snapshot & CSV exporter
    │   ├── ActivityPage.tsx   # Chronological audit trail timeline
    │   ├── SettingsPage.tsx   # Business profile & account preferences
    │   └── AcceptancePage.tsx # Token-based invite & ownership acceptance
    ├── soho/                  # Reusable UI component library
    │   ├── components/        # Buttons, badges, tables, modals, gauges
    │   └── shell/             # Navigation headers, command palette (Ctrl+K)
    └── styles/                # CSS variables, tokens, and animations
```

---

## 3. Component Hierarchy & Layout Architecture

*Diagram reference:* [Diagram 5 in diagrams/frontend.md](diagrams/frontend.md#diagram-5-frontend-component-hierarchy)

The component tree enforces a strict authentication separation:
1. **Unauthenticated Root:** Renders sign-in, registration, or password reset dialogs (`LoginForm.tsx`, `RegisterForm.tsx`). No application shell or workspace context is exposed.
2. **Authenticated Root:** Mounts `WorkspaceContext.Provider` and renders `ProductionAppShell.tsx`:
   * **Top Navigation Bar:** Displays the active business name, workspace selector, currency pill, and user profile avatar.
   * **Sidebar Navigation:** Collapsible vertical rail providing direct links to all operational modules.
   * **Global Command Palette (`CommandMenu.tsx`):** Pressing `Ctrl + K` (or `Cmd + K`) opens a keyboard-driven quick switcher across pages and actions.
   * **Main Content Area:** Renders the active feature page matching the current URL route.

---

## 4. Routing Engine (`frontend/src/app/routes.ts`)

*Diagram reference:* [Diagram 6 in diagrams/frontend.md](diagrams/frontend.md#diagram-6-frontend-routing-and-navigation-diagram)

Instead of introducing heavyweight third-party routing libraries (like react-router-dom) with large bundle overheads, Soho Suite implements a lightweight, deterministic TypeScript routing model:

```typescript
export type AppRoute =
  | { name: 'overview' }
  | { name: 'datasets' }
  | { name: 'dataset-detail'; datasetId: number }
  | { name: 'analytics' }
  | { name: 'activity' }
  | { name: 'reports' }
  | { name: 'expenses' }
  | { name: 'inventory' }
  | { name: 'team' }
  | { name: 'business-settings' }
  | { name: 'profile-settings' }
  | { name: 'invitation-accept' }
  | { name: 'ownership-accept' }
  | { name: 'integration' }
  | { name: 'not-found' }
```

### Complete Implemented Routes Catalog

| Path | Route Identifier | Rendered Page Component | Key Functional Capabilities |
| :--- | :--- | :--- | :--- |
| `/` or `/overview` | `overview` | `OverviewPage.tsx` | Executive dashboard, health score gauge, quick revenue stats, and alerts. |
| `/datasets` | `datasets` | `DatasetPage.tsx` | Dataset library, CSV/XLSX drag-and-drop dropzone, upload status tags. |
| `/datasets/:id` | `dataset-detail` | `DatasetDetailPage.tsx` | Deep schema inspection, column title editor, 20-row preview, confirmation. |
| `/analytics` | `analytics` | `AnalyticsPage.tsx` | Sales trend charts (Recharts), top product performance, health factor breakdown. |
| `/inventory` | `inventory` | `InventoryPage.tsx` | Catalog of products/SKUs, current stock, reorder levels, stock movements. |
| `/expenses` | `expenses` | `ExpensesPage.tsx` | Categorized expense ledger, spend breakdown chart, outflow logging modal. |
| `/team` | `team` | `TeamPage.tsx` | Workspace member roster, role modifications (`OWNER`/`MANAGER`/`VIEWER`), invite generator. |
| `/reports` | `reports` | `ReportsPage.tsx` | Formatted financial snapshots, aggregated summary export, CSV downloads. |
| `/activity` | `activity` | `ActivityPage.tsx` | Chronological audit log of all system mutations and member actions. |
| `/settings/business`| `business-settings`| `SettingsPage.tsx` (Tab 1)| Workspace legal name, tax ID, business currency, and timezone settings. |
| `/settings/profile` | `profile-settings` | `SettingsPage.tsx` (Tab 2)| User first name, last name, phone number, and Firebase email display. |
| `/invitations/accept`| `invitation-accept`| `AcceptancePage.tsx` | Token-based team member invitation acceptance. |
| `/ownership-transfers/accept`| `ownership-accept`| `AcceptancePage.tsx`| Safe 2-step business ownership transfer acceptance. |
| `/tools/integration`| `integration` | Integration Workbench | Developer inspection tool for testing live Spring Boot endpoints. |

---

## 5. State Management & API Communication

### 5.1 Workspace Context (`WorkspaceContext.tsx`)
Multi-tenancy on the frontend is managed centrally via `WorkspaceContext`. When the user signs in:
1. The app invokes `GET /api/businesses` to retrieve all workspaces the user has access to.
2. The context establishes the active business, caching its `id`, `name`, `currency`, `timezone`, and the caller's specific `role`.
3. Changing the active business automatically triggers a re-fetch across all active feature views.

### 5.2 Secure API Transport Layer (`apiTransport.ts`)
*Diagram reference:* [Diagram 8 in diagrams/frontend.md](diagrams/frontend.md#diagram-8-frontend-to-backend-api-communication-flow)

All network traffic flows through `requestJson(path, options)`:
* **Token Ingestion:** Calls `authService.getIdToken()` right before executing `fetch()`, ensuring that expired tokens are automatically refreshed by Firebase before hitting the backend.
* **Credentials Policy:** Sets `credentials: 'omit'` to prevent browser cookies from silently authenticating requests.
* **Idempotency Guarantees:** For mutative POST requests (e.g. uploading datasets), it automatically attaches an `Idempotency-Key` header with a unique UUID.
* **Structured Error Normalization:** Converts HTTP error responses into typed `ApiError` objects containing `status`, `code`, `message`, and `fieldErrors`.

---

## 6. UI/UX Design System & Data Visualization

1. **Dark Mode by Default:** The interface utilizes deep charcoal and slate palettes (`#0B0E14`, `#151A24`, `#1E2536`) with high-contrast emerald, amber, and indigo accent colors to optimize readability.
2. **Dynamic Visualizations:** Recharts are configured with responsive SVG containers (`ResponsiveContainer`), custom tooltips formatted to the business's active currency, and series toggles (`seriesVisibility.ts`).
3. **Defensive UI States:**
   * **Loading Skeletons:** Animated shimmer boxes occupy card and table areas while API promises resolve.
   * **Empty States:** When a workspace has no data, illustrated cards provide clear action buttons ("Upload First Dataset" or "Add Inventory Item").
   * **Field-Level Validation:** Forms display red border highlights and targeted error strings beneath offending inputs when backend 400 responses return field errors.

---

*Continue reading:* [04 — Backend Architecture](04-backend-architecture.md)
