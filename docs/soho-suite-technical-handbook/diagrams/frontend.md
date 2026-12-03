# Soho Suite — Frontend Architecture Diagrams

> **Handbook Section:** Diagrams / Frontend  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Components:** React 19 SPA, Vite, Tailwind CSS v4, Routing, Auth Context, API Transport  

This document contains the structural, behavioral, and state-flow diagrams for the Soho Suite frontend application located in `frontend/src/`.

---

## Diagram 5: Frontend Component Hierarchy

### Beginner Explanation
Think of a React application as a tree of Lego blocks. At the very top is the root application (`App.tsx`), which holds the overall layout (the sidebar, navigation bar, and command menu). Inside that shell, different screens appear depending on what you click—such as the Overview dashboard, the Dataset library, the Analytics view, or the Inventory page.

### Technical Explanation
The React 19 component tree is anchored by `App.tsx` which wraps the entire workspace in `WorkspaceContext`. If unauthenticated, it presents authentication forms (`LoginForm`, `RegisterForm`, `ForgotPasswordModal`). Once authenticated, it renders `ProductionAppShell` which embeds navigation, global command menus, shortcuts, and switches between routed feature components under `frontend/src/features/`.

```mermaid
flowchart TD
    Root["App.tsx (Root Component & Workspace Provider)"]
    
    subgraph AuthBranch["Unauthenticated Flow"]
        AuthView["Authentication Container"]
        LoginForm["LoginForm.tsx (Email & Password)"]
        RegisterForm["RegisterForm.tsx (Name, Email, Password)"]
        ForgotModal["ForgotPasswordModal.tsx (Password Reset Email)"]
        AuthView --> LoginForm
        AuthView --> RegisterForm
        AuthView --> ForgotModal
    end

    subgraph ShellBranch["Authenticated Shell Flow"]
        Shell["ProductionAppShell.tsx (Layout Shell)"]
        TopNav["Top Navigation Bar (Active Business Selector, User Profile Menu)"]
        Sidebar["Sidebar Navigation (Module Links: Overview, Datasets, Analytics, etc.)"]
        CommandMenu["CommandMenu.tsx (Ctrl+K Keyboard Shortcut Palette)"]
        ShortcutsModal["ShortcutsModal.tsx (Help & Keybinding Guide)"]
        
        Shell --> TopNav
        Shell --> Sidebar
        Shell --> CommandMenu
        Shell --> ShortcutsModal
        
        subgraph FeaturePages["Routed Feature Views (frontend/src/features/)"]
            Overview["OverviewPage.tsx\n- HealthGauge\n- RevenueCard\n- RecentActivityList"]
            Datasets["DatasetPage.tsx\n- FileDropzone\n- DatasetTable\n- UploadModal"]
            DatasetDetail["DatasetDetailPage.tsx\n- SchemaInspector\n- ColumnMappingGrid\n- StagedDataPreview"]
            Analytics["AnalyticsPage.tsx\n- SalesTrendChart (Recharts)\n- TopProductsList\n- HealthFactorsBreakdown"]
            Inventory["InventoryPage.tsx\n- InventoryTable\n- AddItemModal\n- StockMovementModal"]
            Expenses["ExpensesPage.tsx\n- ExpenseLedger\n- CategoryBreakdownChart\n- LogExpenseModal"]
            Team["TeamPage.tsx\n- MemberList\n- InviteUserModal\n- OwnershipTransferModal"]
            Reports["ReportsPage.tsx\n- SnapshotExporter\n- CSVDownloadButton"]
            Activity["ActivityPage.tsx\n- AuditTimeline\n- FilterControls"]
            Settings["SettingsPage.tsx\n- BusinessProfileForm\n- UserProfileForm"]
        end
        
        Shell --> FeaturePages
    end

    Root -->|No Active Firebase User| AuthBranch
    Root -->|Active User + Verified Token| ShellBranch
```

---

## Diagram 6: Frontend Routing and Navigation Diagram

### Beginner Explanation
When you click on links in the app (like "Datasets" or "Analytics"), the browser doesn't reload the entire website from scratch. Instead, an internal traffic controller (`routes.ts`) instantly swaps the view on your screen. This diagram maps out every single valid address (URL) in the application and what screen it opens.

### Technical Explanation
The routing system is governed deterministically by `frontend/src/app/routes.ts` via the `resolveRoute(pathname: string): AppRoute` function and its companion `hrefForRoute(route: AppRoute): string`. It supports parameter extraction for nested resource paths (e.g. `/datasets/123`), path normalization, and graceful fallback to a `not-found` state without external heavy routing dependencies.

```mermaid
flowchart TD
    URLInput["Browser URL Path (window.location.pathname)"] --> Router{"resolveRoute(pathname)"}
    
    Router -->|"/" or "/overview"| RouteOverview["AppRoute: { name: 'overview' }\n-> Renders OverviewPage.tsx"]
    Router -->|"/datasets"| RouteDatasets["AppRoute: { name: 'datasets' }\n-> Renders DatasetPage.tsx"]
    Router -->|"/datasets/:id"| RouteDatasetDetail["AppRoute: { name: 'dataset-detail', datasetId }\n-> Renders DatasetDetailPage.tsx"]
    Router -->|"/analytics"| RouteAnalytics["AppRoute: { name: 'analytics' }\n-> Renders AnalyticsPage.tsx"]
    Router -->|"/inventory"| RouteInventory["AppRoute: { name: 'inventory' }\n-> Renders InventoryPage.tsx"]
    Router -->|"/expenses"| RouteExpenses["AppRoute: { name: 'expenses' }\n-> Renders ExpensesPage.tsx"]
    Router -->|"/team"| RouteTeam["AppRoute: { name: 'team' }\n-> Renders TeamPage.tsx"]
    Router -->|"/reports"| RouteReports["AppRoute: { name: 'reports' }\n-> Renders ReportsPage.tsx"]
    Router -->|"/activity"| RouteActivity["AppRoute: { name: 'activity' }\n-> Renders ActivityPage.tsx"]
    Router -->|"/settings/business"| RouteBizSettings["AppRoute: { name: 'business-settings' }\n-> Renders SettingsPage.tsx (Business Tab)"]
    Router -->|"/settings/profile"| RouteProfSettings["AppRoute: { name: 'profile-settings' }\n-> Renders SettingsPage.tsx (Profile Tab)"]
    Router -->|"/invitations/accept"| RouteInviteAccept["AppRoute: { name: 'invitation-accept' }\n-> Renders AcceptancePage.tsx"]
    Router -->|"/ownership-transfers/accept"| RouteOwnerAccept["AppRoute: { name: 'ownership-accept' }\n-> Renders AcceptancePage.tsx"]
    Router -->|"/tools/integration"| RouteWorkbench["AppRoute: { name: 'integration' }\n-> Renders Live Integration Workbench"]
    Router -->|Unmatched Path| RouteNotFound["AppRoute: { name: 'not-found' }\n-> Renders 404 Not Found Screen"]
```

---

## Diagram 7: Frontend Authentication & Protected-Route Flow

### Beginner Explanation
Before you can view your private business dashboard, Soho Suite checks who you are. This diagram shows the security checkpoint: if you are not signed in, you are held at the login screen. Even if you sign in, if you haven't verified your email address, Soho Suite displays a verification banner and blocks access to sensitive business data until you click the confirmation link sent to your email.

### Technical Explanation
The authentication guard is orchestrated between `frontend/src/auth/authService.ts`, Firebase's `onAuthStateChanged` reactive observer, and `App.tsx`. The application stores no persistent auth tokens in cookies or `localStorage`; it relies entirely on the Firebase Client SDK memory cache and automatically refreshes tokens via `auth.currentUser.getIdToken()`.

```mermaid
sequenceDiagram
    autonumber
    actor User as User Browser
    participant App as App.tsx (Root Guard)
    participant FBAuth as Firebase Auth Client SDK
    participant API as Backend REST API

    User->>App: Opens Application URL
    App->>FBAuth: onAuthStateChanged(auth, callback)
    
    alt User is null (Logged Out)
        FBAuth-->>App: User is null
        App->>User: Render Auth Screen (Login / Register / Password Reset)
    else User is authenticated
        FBAuth-->>App: UserCredential (uid, email, emailVerified: false)
        alt emailVerified == false
            App->>User: Display "Verify Your Email" Banner\n(Gated from Workspace API calls)
        else emailVerified == true
            App->>FBAuth: user.getIdToken()
            FBAuth-->>App: JWT Bearer Token
            App->>API: GET /api/businesses (Check Workspace Memberships)
            
            alt No Workspaces Found
                API-->>App: 200 OK (Empty List)
                App->>User: Render "Create Your First Business" Onboarding Form
            else Active Workspace Found
                API-->>App: 200 OK (List of Businesses + Active Business ID)
                App->>User: Render Shell & Active Route Feature Page
            end
        end
    end
```

---

## Diagram 8: Frontend-to-Backend API Communication Flow

### Beginner Explanation
Whenever the frontend needs information from the server—like loading your sales chart or uploading a spreadsheet—it uses an API client (`apiTransport.ts`). This diagram shows how the client automatically attaches your security badge (the Bearer token), makes sure the server's web address is formatted correctly, and translates any server errors into clear, friendly error messages.

### Technical Explanation
All frontend HTTP communication routes through `frontend/src/api/apiTransport.ts` and `frontend/src/api/apiClient.ts`. The transport layer enforces security best practices: omitting credentials (cookies), validating URLs via `resolveApiBaseUrl`, attaching a freshly generated `Idempotency-Key` for mutative operations, and transforming HTTP 4xx/5xx responses into structured `ApiError` instances with field-level validation mappings.

```mermaid
flowchart TD
    Caller["UI Component (e.g. AnalyticsPage.tsx)"] --> Call["Calls api.analytics.getOverview(businessId)"]
    Call --> Transport["apiTransport.ts: requestJson(path, options)"]
    
    Transport --> UrlResolve["resolveApiBaseUrl(VITE_API_BASE_URL)\nValidates Protocol & Strips Trailing Slashes"]
    Transport --> TokenFetch["authService.ts: getIdToken()\nObtains Active Firebase RS256 JWT"]
    
    Transport --> PrepareHeaders["Assemble HTTP Headers:\n- Authorization: Bearer <JWT>\n- Content-Type: application/json\n- Idempotency-Key: <UUID> (if mutative POST)"]
    
    PrepareHeaders --> ExecuteFetch["window.fetch(url, {\n  method, headers, mode: 'cors', credentials: 'omit'\n})"]
    
    ExecuteFetch --> ResponseCheck{"Response Status Code"}
    
    ResponseCheck -->|200 - 299 Success| ParseJson["Parse JSON Body & Return Typed DTO"]
    ParseJson --> Caller
    
    ResponseCheck -->|401 Unauthorized| EmitAuthErr["Throw ApiError(401, 'UNAUTHORIZED')\nTriggers Token Refresh or Relogin"]
    ResponseCheck -->|403 Forbidden| EmitPermErr["Throw ApiError(403, 'FORBIDDEN')\nDisplays Permission Denied Toast"]
    ResponseCheck -->|400 / 422 Bad Request| EmitValErr["Throw ApiError with fieldErrors Record\nHighlights Red Input Fields in UI"]
    ResponseCheck -->|409 Conflict| EmitConflictErr["Throw ApiError(409, 'IDEMPOTENCY_CONFLICT')\nPrompts User with Conflict Modal"]
    ResponseCheck -->|500 Server Error| EmitServerErr["Throw ApiError(500, 'SERVER_ERROR')\nDisplays Error State Card"]
```

---

## Diagram 9: Frontend State and Data-Loading Flow

### Beginner Explanation
This diagram explains what happens on your screen while data is loading. When you switch to a new tab, the UI shows a clean skeleton or spinner so you know it's working. If the server sends back data, the charts and cards appear. If there's an error, it displays an error banner with a retry button. If you have no data yet (like a brand new account), it displays an inviting "empty state" encouraging you to upload your first dataset.

### Technical Explanation
State management in feature pages follows a deterministic state machine pattern: `IDLE -> LOADING -> (SUCCESS | EMPTY | ERROR)`. As illustrated below, components prevent stale data races using cancellation tokens or request sequence guards (`requestSequence.ts`), ensuring late network responses from abandoned tab switches do not overwrite current view state.

```mermaid
stateDiagram-v2
    [*] --> Idle: Mount Page Component
    
    Idle --> Loading: Fetch Triggered (Workspace Active or Date Range Changed)
    
    state Loading {
        [*] --> RenderSkeleton: Display Shimmer Cards / Loading Indicator
        RenderSkeleton --> AwaitNetwork: Await API Promise
    }
    
    Loading --> Success: HTTP 200 with Valid Records
    Loading --> Empty: HTTP 200 with 0 Records
    Loading --> Error: HTTP 4xx / 5xx or Network Failure
    
    state Success {
        RenderData: Render Recharts Visualizations & Tables
        UserInteraction: Filter by Date, Sort Columns, or Search
    }
    
    state Empty {
        RenderEmptyCard: Show 'No Data Found' Illustration
        ActionPrompt: Display 'Upload Dataset' or 'Add Item' Button
    }
    
    state Error {
        RenderErrorBanner: Display User-Friendly Message
        RetryButton: User clicks 'Retry Request'
    }
    
    UserInteraction --> Loading: User Updates Date Filter
    RetryButton --> Loading: Retrying Failed Fetch
    ActionPrompt --> [*]: User Navigates to Creation Flow
```
