# 07 — Authentication, Authorization & Security Architecture

> **Handbook Module:** 07 / Authentication & Security  
> **Source Commit:** `9043d77` on branch `main`  
> **Source Root:** `backend/src/main/java/com/sohosuite/backend/security/` & `frontend/src/auth/`  
> **Related Diagrams:** [Authentication & Security Diagrams](diagrams/authentication-security.md) (Diagrams 16 to 20)  

---

## 1. Security Philosophy & Threat Model

### Level 1 — Beginner Explanation
Security in Soho Suite is designed around one golden rule: **Never trust the user's web browser.**
A web browser runs on a customer's laptop or phone, which means a clever user could try to edit the code or change the numbers. To prevent this:
1. **Passwords never touch our server:** Google Firebase handles your login. Our backend never sees or stores your password.
2. **Every single request is checked:** Just like showing your boarding pass at every gate in an airport, your browser must send an unforgeable digital token on every single click.
3. **Email verification is required:** You cannot view private company numbers until you verify ownership of your email address.
4. **Workspaces are airtight:** Even if an attacker guesses your company's database ID, our server will refuse to show a single number unless they are a confirmed member of your workspace.

### Level 2 — Technical Explanation
Soho Suite implements a **Zero-Trust, Stateless Bearer Token Architecture**. It addresses OWASP Top 10 vulnerabilities through:
* **Decoupled Identity Provisioning:** Passwords, hashing (scrypt/bcrypt), and credential leaks are delegated to Google Firebase Authentication.
* **Cryptographic Token Verification:** Spring Boot uses the Google Firebase Admin SDK to verify RS256 digital signatures using rotating Google public X.509 certs.
* **Strict Tenant Scoping:** Every SQL query is parameterized with `business_id` and verified against the caller's authenticated `UID`.
* **Zero Session Fixation:** Spring Security operates with `SessionCreationPolicy.STATELESS` and credentials omitted (`credentials: 'omit'`), defeating Cross-Site Request Forgery (CSRF).

---

## 2. Firebase Dual-Token Authentication Model

*Diagram reference:* [Diagram 16 in diagrams/authentication-security.md](diagrams/authentication-security.md#diagram-16-firebase-sign-in-sequence-diagram)

The authentication architecture separates identity issuance from identity verification:

```mermaid
flowchart LR
    subgraph Client["Browser Client (React)"]
        User["User Credentials"] -->|1. Sign In| SDK["Firebase Client SDK"]
        SDK -->|4. Obtains RS256 JWT| TokenMemory["In-Memory Token Cache"]
    end

    subgraph GoogleCloud["Google Identity Platform"]
        SDK -->|2. Exchange| AuthServer["Firebase Auth API"]
        AuthServer -->|3. Signed ID Token| SDK
    end

    subgraph Backend["Spring Boot API"]
        TokenMemory -->|5. HTTP Bearer Token| Filter["FirebaseBearerTokenFilter"]
        Filter -->|6. Verify Certs| AdminSDK["Firebase Admin SDK"]
        AdminSDK -->|7. Identity Claims| SecurityCtx["SecurityContextHolder"]
    end
```

### JWT Claims Inspected by Soho Suite
When the backend verifies an incoming token, it unpacks and validates the following standard claims:
* `iss`: Must equal `https://securetoken.google.com/<FIREBASE_PROJECT_ID>`.
* `sub`: The unique Firebase User ID (`UID`), mapped to `public.users.firebase_uid`.
* `aud`: Must match the configured Firebase Project ID.
* `exp`: Unix timestamp. Tokens older than 1 hour are rejected with `401 UNAUTHORIZED`.
* `email_verified`: Boolean flag. Must be `true` to pass `FirebaseEmailPolicy`.

---

## 3. The Backend Security Filter Gauntlet

*Diagram reference:* [Diagram 17 & 18 in diagrams/authentication-security.md](diagrams/authentication-security.md#diagram-17-authenticated-api-request-sequence-diagram)

The Spring Security filter chain (`SecurityConfig.java`) enforces a multi-stage validation gauntlet on every request:

```text
Incoming Request
  │
  ├──> [1. CORS Check] ──> Does Origin match ${CORS_ALLOWED_ORIGINS}?
  │                         No  ──> 403 Forbidden / Preflight Drop
  │                         Yes ──> Continue
  │
  ├──> [2. Header Check] ──> Does 'Authorization' start with 'Bearer '?
  │                          No  ──> 401 UNAUTHORIZED (Missing Bearer Token)
  │                          Yes ──> Continue
  │
  ├──> [3. Crypto Check] ──> Is RS256 signature valid and not expired?
  │                          No  ──> 401 UNAUTHORIZED (Invalid Token)
  │                          Yes ──> Continue
  │
  ├──> [4. Email Check] ──> Is 'email_verified' claim true?
  │                         No  ──> 401 UNAUTHORIZED (Email Not Verified)
  │                         Yes ──> Continue
  │
  └──> [5. Establish Identity] ──> Set VerifiedFirebaseIdentity in SecurityContext
```

### Email Verification Policy (`FirebaseEmailPolicy.java`)
Unlike platforms that allow unverified email addresses to create and modify business workspaces, Soho Suite enforces email verification as a hard gate. If a user signs up but does not click the confirmation link in their email inbox, `FirebaseEmailPolicy` immediately halts execution with HTTP 401:

```java
public final class FirebaseEmailPolicy {
    public static void enforce(FirebaseToken token) {
        if (!token.isEmailVerified()) {
            throw new InvalidFirebaseTokenException("Email address must be verified before accessing Soho Suite");
        }
    }
}
```

---

## 4. Role-Based Access Control (RBAC) & Tenant Isolation

*Diagram reference:* [Diagram 19 in diagrams/authentication-security.md](diagrams/authentication-security.md#diagram-19-authorization-and-businessworkspace-ownership-flow)

### 4.1 Role Hierarchy & Capabilities

| Capability / Action | `OWNER` | `MANAGER` | `VIEWER` | Non-Member |
| :--- | :---: | :---: | :---: | :---: |
| View Dashboards & KPIs | Allowed | Allowed | Allowed | Denied (403) |
| Read Datasets & Paged Rows | Allowed | Allowed | Allowed | Denied (403) |
| Upload & Stage Datasets | Allowed | Allowed | Denied (403) | Denied (403) |
| Confirm Column Mappings | Allowed | Allowed | Denied (403) | Denied (403) |
| Adjust Stock & Log Movements | Allowed | Allowed | Denied (403) | Denied (403) |
| Record Operating Expenses | Allowed | Allowed | Denied (403) | Denied (403) |
| Issue Team Invitations | Allowed | Allowed | Denied (403) | Denied (403) |
| Export Financial Summaries (CSV) | Allowed | Allowed | Allowed | Denied (403) |
| Update Business Settings & Legal Name | Allowed | Denied (403) | Denied (403) | Denied (403) |
| Modify Member Roles / Remove Members | Allowed | Denied (403) | Denied (403) | Denied (403) |
| Initiate Ownership Handover | Allowed | Denied (403) | Denied (403) | Denied (403) |
| Delete Business Workspace | Allowed | Denied (403) | Denied (403) | Denied (403) |

### 4.2 Exactly One Owner Guarantee
In Flyway migration `V11__enforce_exactly_one_business_owner.sql`, a PostgreSQL partial unique index guarantees that a business can never have zero or multiple active owners:

```sql
CREATE UNIQUE INDEX uq_business_single_owner 
ON public.business_membership (business_id) 
WHERE role = 'OWNER';
```

### 4.3 Safe 2-Step Ownership Transfer Handshake
Transferring ownership of a company is a high-risk operation that could result in accidental lockout. Soho Suite prevents accidental loss of control using a two-step handshake:
1. **Initiation:** The current `OWNER` calls `POST /api/businesses/{id}/ownership-transfer` specifying the target user. Soho Suite generates a secure, time-limited cryptographic transfer token.
2. **Acceptance:** The target user must explicitly call `POST /api/businesses/ownership-transfer/accept` with the token. Only upon successful redemption is the target promoted to `OWNER` and the former owner demoted to `MANAGER` within a single atomic database transaction.

---

## 5. Security Boundaries & Trust Zones

*Diagram reference:* [Diagram 20 in diagrams/authentication-security.md](diagrams/authentication-security.md#diagram-20-security-boundary--trust-zone-diagram)

The application separates infrastructure into four distinct trust boundaries:
1. **Public Internet (Zone 0):** Untrusted web browsers. All traffic must use TLS 1.3 encryption.
2. **Identity Cloud (Zone 1):** Google Firebase. Responsible for authentication secrets, key rotation, and brute-force login protection.
3. **Application Compute (Zone 2):** Render Docker Container. Runs as unprivileged non-root user `soho` (UID 1000). Secrets are injected exclusively at runtime via environment variables (`DB_PASSWORD`, `GOOGLE_APPLICATION_CREDENTIALS`).
4. **Persistence Cloud (Zone 3):** Neon Serverless PostgreSQL. Accepts connections only over TLS-encrypted JDBC sockets with strict database user permissions.

---

*Continue reading:* [08 — Business Workflows](08-business-workflows.md)
