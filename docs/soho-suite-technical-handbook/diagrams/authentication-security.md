# Soho Suite — Authentication & Security Diagrams

> **Handbook Section:** Diagrams / Authentication & Security  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Layers:** Firebase Client SDK, Firebase Admin SDK, Spring Security, RBAC, Multi-Tenant Boundaries  

This document illustrates the end-to-end security architecture of Soho Suite, covering identity provisioning, token verification, tenant authorization, ownership transfers, and trust boundaries.

---

## Diagram 16: Firebase Sign-In Sequence Diagram

### Beginner Explanation
When you type your email and password to log in, your password never goes to our Spring Boot backend. Instead, it goes directly to Google Firebase's secure authentication servers. If your credentials are correct, Google gives your browser a signed digital badge (called a JWT ID Token). Your browser then uses that badge to talk to our backend.

### Technical Explanation
The authentication ceremony occurs entirely between the client browser and Google's Firebase Authentication service. The client utilizes the Firebase JavaScript SDK to exchange email/password or OAuth credentials for a signed RS256 JWT ID token containing user metadata (`uid`, `email`, `email_verified`, `iss`, `exp`).

```mermaid
sequenceDiagram
    autonumber
    actor User as Business User
    participant Browser as React SPA (AuthService.ts)
    participant Google as Firebase Auth Server (Google IdP)
    participant Backend as Spring Boot API (UserController)
    participant DB as PostgreSQL (public.users)

    User->>Browser: Enters email and password, clicks "Sign In"
    Browser->>Google: signInWithEmailAndPassword(auth, email, password)
    
    alt Invalid Password or Account Not Found
        Google-->>Browser: FirebaseError (auth/wrong-password or auth/user-not-found)
        Browser->>User: Display "Invalid email or password" error
    else Valid Credentials
        Google-->>Browser: UserCredential (User object + ID Token + Refresh Token)
        
        alt emailVerified is false
            Browser->>User: Display "Please verify your email address to unlock workspace"
        else emailVerified is true
            Browser->>Backend: GET /api/users/me\n[Authorization: Bearer <ID_TOKEN>]
            Backend->>DB: Query user by firebase_uid
            alt First time user login (profile not yet synced)
                Backend->>DB: INSERT INTO public.users (firebase_uid, email, created_at)
                DB-->>Backend: Created User Entity
            end
            Backend-->>Browser: 200 OK (UserProfileResponse DTO)
            Browser->>User: Redirect to Dashboard / Workspace Shell
        end
    end
```

---

## Diagram 17: Authenticated API Request Sequence Diagram

### Beginner Explanation
Every time your browser clicks a button in Soho Suite (like "Add Expense" or "View Sales"), it must show its digital badge to the server. The server verifies that the badge is genuine, checks if your email is verified, looks up which business you are trying to access, and makes sure you have permission to do what you're asking.

### Technical Explanation
This sequence diagram illustrates the lifecycle of an authenticated API request hitting a protected endpoint (`GET /api/businesses/{id}/analytics/overview`). It demonstrates how `FirebaseBearerTokenFilter` intercepts the request before it reaches Spring MVC controllers, validating signature cryptography and tenant role claims:

```mermaid
sequenceDiagram
    autonumber
    actor Client as Frontend Client (React)
    participant Filter as FirebaseBearerTokenFilter
    participant Verifier as FirebaseTokenVerifier (Admin SDK)
    participant Controller as AnalyticsController
    participant Service as AnalyticsService
    participant MembershipRepo as BusinessMembershipRepository
    participant DB as PostgreSQL

    Client->>Filter: GET /api/businesses/5/analytics/overview\nHeader: Authorization: Bearer <JWT_TOKEN>
    
    Filter->>Filter: Extract Bearer Token from Header
    alt No Bearer Header Present
        Filter-->>Client: 401 UNAUTHORIZED\n{"code": "UNAUTHORIZED", "message": "A valid Firebase ID token is required"}
    else Bearer Token Found
        Filter->>Verifier: verifyToken(rawToken)
        Verifier->>Verifier: Cryptographic check (Google Public X.509 certs, expiry, issuer)
        
        alt Signature Invalid or Expired
            Verifier-->>Filter: InvalidFirebaseTokenException
            Filter-->>Client: 401 UNAUTHORIZED
        else Token Valid
            Verifier->>Verifier: Check email_verified claim (FirebaseEmailPolicy)
            alt Email Not Verified
                Verifier-->>Filter: InvalidFirebaseTokenException("Email must be verified")
                Filter-->>Client: 401 UNAUTHORIZED
            else Token Verified & Email Confirmed
                Verifier-->>Filter: VerifiedFirebaseIdentity(uid: "usr_abc123", email: "user@example.com")
                Filter->>Filter: Establish SecurityContextHolder
                Filter->>Controller: Forward to AnalyticsController.getOverview(businessId: 5)
                
                Controller->>Service: getOverview(5, identity)
                Service->>MembershipRepo: findByBusinessIdAndUserFirebaseUid(5, "usr_abc123")
                MembershipRepo->>DB: SELECT * FROM business_membership WHERE business_id = 5 AND ...
                DB-->>MembershipRepo: Membership row or null
                
                alt User is not a member of business 5
                    Service-->>Client: 403 FORBIDDEN\n{"code": "ACCESS_DENIED", "message": "Access is denied"}
                else User is OWNER, MANAGER, or VIEWER
                    Service->>DB: Query sales telemetry and dataset rows
                    DB-->>Service: Metric results
                    Service-->>Controller: AnalyticsOverviewResponse
                    Controller-->>Client: 200 OK + JSON Payload
                end
            end
        end
    end
```

---

## Diagram 18: Token Verification & Rejection Flow

### Beginner Explanation
This diagram is a flowchart of our server's security guard. It shows every test a digital badge must pass before the server will even look at your data request. If any single test fails, the request is instantly rejected with a clear 401 Unauthorized code.

### Technical Explanation
The token verification decision tree executed inside `FirebaseBearerTokenFilter.java` and `FirebaseTokenVerifier.java`:

```mermaid
flowchart TD
    Start["Incoming HTTP Request"] --> ExtractHeader["Read 'Authorization' Header"]
    
    ExtractHeader --> CheckBearer{"Starts with 'Bearer '?"}
    CheckBearer -->|No| RejectNoToken["Reject: HTTP 401 UNAUTHORIZED\nCode: UNAUTHORIZED\nHeader: WWW-Authenticate: Bearer"]
    CheckBearer -->|Yes| ExtractJWT["Extract raw JWT string"]
    
    ExtractJWT --> ParseSignature{"Verify RS256 signature\nvia Firebase Admin SDK"}
    ParseSignature -->|Invalid Sig| RejectSig["Reject: HTTP 401 UNAUTHORIZED\nCode: INVALID_TOKEN"]
    ParseSignature -->|Valid Sig| CheckExpiry{"Check 'exp' Claim\n(Current Time < Expiry)"}
    
    CheckExpiry -->|Expired| RejectExp["Reject: HTTP 401 UNAUTHORIZED\nCode: TOKEN_EXPIRED"]
    CheckExpiry -->|Active| CheckIssuer{"Check 'iss' Claim\n(https://securetoken.google.com/<PROJECT_ID>)"}
    
    CheckIssuer -->|Mismatch| RejectIss["Reject: HTTP 401 UNAUTHORIZED\nCode: INVALID_ISSUER"]
    CheckIssuer -->|Matches| CheckEmailPolicy{"Check 'email_verified' claim\n(FirebaseEmailPolicy.java)"}
    
    CheckEmailPolicy -->|false| RejectEmail["Reject: HTTP 401 UNAUTHORIZED\nCode: EMAIL_NOT_VERIFIED\nMessage: Email verification is required"]
    CheckEmailPolicy -->|true| BuildIdentity["Construct VerifiedFirebaseIdentity\n(uid, email, claims)"]
    
    BuildIdentity --> SetContext["SecurityContextHolder.getContext().setAuthentication(...)"]
    SetContext --> PassToFilterChain["Proceed to Next Filter / DispatcherServlet"]
```

---

## Diagram 19: Authorization and Business Workspace Ownership Flow

### Beginner Explanation
Soho Suite supports team collaboration. A business has one Owner (who has total control), Managers (who can manage stock, add expenses, and upload sales), and Viewers (who can only look at charts). This diagram shows how the system checks your role before allowing actions like changing business settings or transferring ownership.

### Technical Explanation
This diagram illustrates the Role-Based Access Control (RBAC) and business tenant isolation logic implemented across `BusinessService.java`, `BusinessCollaborationService.java`, and database migration constraints (`V10` and `V11` enforcing exactly one `OWNER` per business):

```mermaid
flowchart TD
    Action["User Attempts Action on Business ID X"] --> CheckMember{"Is User a Member of Business X?"}
    
    CheckMember -->|No| Deny403["403 FORBIDDEN (BusinessAccessDeniedException)"]
    CheckMember -->|Yes| InspectRole{"Inspect User Role in business_membership"}
    
    InspectRole -->|Role: VIEWER| ViewerAllowed{"Is Action Read-Only?"}
    ViewerAllowed -->|Read (GET)| AllowRead["Allow: View Dashboards, Datasets, Inventory, Reports"]
    ViewerAllowed -->|Write / Mutate| DenyViewer["403 FORBIDDEN: Viewers cannot perform write operations"]
    
    InspectRole -->|Role: MANAGER| ManagerAllowed{"Is Action Destructive or Ownership-Level?"}
    ManagerAllowed -->|Settings / Delete Biz / Transfer Ownership| DenyManager["403 FORBIDDEN: Requires OWNER Role"]
    ManagerAllowed -->|Operational Write| AllowManager["Allow: Upload/Confirm Datasets, Add Inventory, Log Expenses, Invite Members"]
    
    InspectRole -->|Role: OWNER| OwnerAllowed["Allow All Operations:\n- Edit Business Profile & Legal Name\n- Delete Business / Workspace\n- Initiate 2-Step Ownership Transfer\n- Modify Member Roles & Remove Members"]
```

---

## Diagram 20: Security Boundary & Trust-Zone Diagram

### Beginner Explanation
A "trust zone" diagram is like a map of a high-security building showing public areas, employee-only areas, and high-security vaults. In Soho Suite:
- The **Public Zone** is the internet (untrusted).
- The **Identity Zone** is Google's Firebase (trusted identity provider).
- The **Application Zone** is our Spring Boot server inside Docker on Render (internal trust boundary).
- The **Data Zone** is our PostgreSQL database (private, accessible only over encrypted SSL from the backend).

### Technical Explanation
The security topology separates network segments into distinct trust zones, enforcing transport-layer encryption (TLS 1.3), non-root container user execution, secret isolation, and strict parameterization to prevent SQL injection and cross-tenant data leakage:

```mermaid
flowchart TD
    subgraph Zone0["Untrusted Public Zone (Internet)"]
        Browser["User Web Browser (Client Machine)"]
    end

    subgraph Zone1["External Identity Trust Zone (Google Cloud)"]
        FirebaseIdP["Google Firebase Authentication\n- Key Rotation\n- Token Revocation Checks\n- OAuth Handshakes"]
    end

    subgraph Zone2["Application Compute Trust Zone (Render Container)"]
        direction TB
        CORSBoundary["CORS Origin Validation (sohosuite.security.cors.allowed-origins)"]
        ContainerUser["Non-Root Container User: 'soho' (UID/GID)"]
        JVMSandbox["Java 25 JVM Runtime (-XX:MaxRAMPercentage=60.0)"]
        SecretsInject["Environment Variables Injected at Runtime\n(DB_URL, DB_USERNAME, DB_PASSWORD, GOOGLE_APPLICATION_CREDENTIALS)\n*Never baked into Docker image*"]
        
        CORSBoundary --> ContainerUser
        ContainerUser --> JVMSandbox
        SecretsInject -.-> JVMSandbox
    end

    subgraph Zone3["Persistence Trust Zone (Neon PostgreSQL)"]
        direction TB
        SSLProxy["TLS 1.3 Encrypted Socket (sslmode=require)"]
        TenantTables["PostgreSQL Relational Tables\n- Scoped by business_id foreign keys\n- Flyway Schema Constraints"]
        SSLProxy --> TenantTables
    end

    Browser -->|HTTPS TLS 1.3 (Public Internet)| FirebaseIdP
    Browser -->|HTTPS TLS 1.3 + Bearer JWT| CORSBoundary
    JVMSandbox -->|Google Admin SDK Verification| FirebaseIdP
    JVMSandbox -->|JDBC over TLS Port 5432| SSLProxy
```
