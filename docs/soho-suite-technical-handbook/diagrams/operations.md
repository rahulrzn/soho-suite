# Soho Suite — Operational Diagrams

> **Handbook Section:** Diagrams / Operations & Maintenance  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Layers:** Application Boot, Flyway Execution, Testcontainers QA, Logging, Observability  

This document contains operational flowcharts covering application startup, schema migrations, testing harness architecture, and external service failure modes.

---

## Diagram 48: Application Startup Lifecycle

### Beginner Explanation
When you click "Run" on the backend, Spring Boot doesn't just start listening on the web immediately. It goes through a careful checklist:
1. It reads your settings and environment variables.
2. It initializes the database connection.
3. Flyway checks and applies any pending database migrations.
4. It sets up security filters and connects to Firebase.
5. Finally, it announces that the server is ready to accept web visitors on port 8080.

### Technical Explanation
The boot lifecycle of `BackendApplication.java` orchestrated by Spring Boot 4.1.1:

```mermaid
flowchart TD
    Start["Main Method: BackendApplication.main(args)"] --> InitContext["SpringApplication.run()\nCreate AnnotationConfigServletWebServerApplicationContext"]
    
    InitContext --> LoadEnv["Load Environment & Application Properties:\napplication.properties + System ENV (${DB_URL}, ${PORT:8080})"]
    
    LoadEnv --> InitHikari["Initialize HikariCP DataSource Pool:\nConnect to PostgreSQL via JDBC"]
    
    InitHikari --> FlywayMigrate["FlywayAutoConfiguration:\nRun Flyway.migrate() across public schema (V1 to V12)"]
    
    FlywayMigrate --> InitJPA["Initialize Hibernate / Spring Data JPA:\nCreate EntityManagerFactory & Validate Mappings (ddl-auto=none)"]
    
    InitJPA --> InitFirebase["Initialize FirebaseConfig:\nConfigure FirebaseApp with GOOGLE_APPLICATION_CREDENTIALS"]
    
    InitFirebase --> InitSecurity["Build SecurityFilterChain:\nRegister CorsFilter, FirebaseBearerTokenFilter, and Exception Handlers"]
    
    InitSecurity --> StartTomcat["Start Embedded Tomcat Web Server:\nBind to Port ${PORT:8080}"]
    
    StartTomcat --> Ready["Application Ready:\nAccepting Incoming HTTP Requests"]
```

---

## Diagram 49: Database Migration Execution Flow

### Beginner Explanation
What happens if someone adds a new table while you are asleep? Flyway handles that automatically! When the backend boots, Flyway checks a special history table inside PostgreSQL. If any migration files in `backend/src/main/resources/db/migration` are newer than what is recorded in the history table, Flyway executes them in exact alphabetical order.

### Technical Explanation
The Flyway execution loop during application bootstrap:

```mermaid
flowchart TD
    Boot["Spring Boot Starts Flyway Bean"] --> LockHistory["Acquire Lock on public.flyway_schema_history"]
    
    LockHistory --> ScanClassPath["Scan Classpath: db/migration/*.sql"]
    ScanClassPath --> CompareVersions["Compare Available Scripts (V1 - V12) against applied rows in DB"]
    
    CompareVersions --> CheckPending{"Are there unapplied migrations?"}
    
    CheckPending -->|No| ReleaseLock["Release Lock -> Database Schema is Up To Date"]
    
    CheckPending -->|Yes| ApplyLoop["For Each Pending Migration (e.g. V12):"]
    
    ApplyLoop --> BeginTx["Begin Database Transaction"]
    BeginTx --> ExecuteSQL["Execute Migration DDL / SQL"]
    
    ExecuteSQL --> Result{"Execution Status"}
    Result -->|Failure / Syntax Error| RollbackTx["Rollback Transaction\nRecord failed status in flyway_schema_history\nAbort Application Startup (Fast Failure)"]
    
    Result -->|Success| RecordSuccess["INSERT INTO flyway_schema_history\n(version, description, script, checksum, installed_by, execution_time, success = true)"]
    RecordSuccess --> CommitTx["Commit Transaction"]
    CommitTx --> NextMigration{"More Pending Scripts?"}
    
    NextMigration -->|Yes| ApplyLoop
    NextMigration -->|No| ReleaseLock
```

---

## Diagram 50: Testing Architecture & Test Execution Flow

### Beginner Explanation
How do we know the code works without testing it manually every day? We have an automated test suite!
- On the frontend: **Vitest** runs 52 unit tests in less than 3 seconds to check that buttons, menus, and formatters work.
- On the backend: **Testcontainers** automatically spins up a real, temporary PostgreSQL database inside Docker, runs all 124 backend tests against real database tables, and destroys the temporary database when finished.

### Technical Explanation
The dual testing harness architecture across `frontend/` and `backend/`:

```mermaid
flowchart TD
    subgraph FrontendTesting["Frontend Test Suite (Vitest 5.1.0)"]
        RunVitest["Command: npm test (vitest run)"]
        UnitTests["52 Vitest Unit & Integration Tests:\n- routes.test.ts (Routing resolution)\n- apiConfig.test.ts (URL safety)\n- apiTransport.test.ts (Token injection)\n- dashboardData.test.ts (Calculations)\n- membershipRole.test.ts (RBAC)"]
        FastFeedback["Execution Time: ~2.5 seconds\nZero External Network Calls (Mock Fetch)"]
        RunVitest --> UnitTests --> FastFeedback
    end

    subgraph BackendTesting["Backend Test Suite (Maven & Testcontainers)"]
        RunMvn["Command: ./mvnw test"]
        DockerDetect{"Is Docker Daemon Running?"}
        
        DockerDetect -->|No| FastSkip["@EnabledIf('isDockerAvailable') skips Testcontainers tests;\nRuns unit tests in isolation"]
        DockerDetect -->|Yes| LaunchPG["Testcontainers spins up postgres:16-alpine container on random port"]
        
        LaunchPG --> RunFlyway["Run Flyway migrations on ephemeral database"]
        RunFlyway --> ExecTests["124 Spring Boot Tests:\n- BusinessModelTests & BusinessMembershipTests\n- DatasetAuthorizationTests & DatasetIdempotencyTests\n- SalesMetricsCalculatorTests & HealthScoreCalculatorTests\n- Concurrency & Stock Reduction Race Condition Tests"]
        
        ExecTests --> DestroyContainer["Destroy ephemeral test container & prune volumes"]
    end
```

---

## Diagram 51: Logging and Error-Observability Flow

### Beginner Explanation
When something goes wrong in the cloud, how do developers find the problem? Our server writes clean log messages. It never writes sensitive passwords or customer emails to the logs. Render captures these messages and displays them in a real-time console so developers can monitor the health of the system.

### Technical Explanation
The observability pipeline transforms exceptions and HTTP access events into structured, sanitized log streams:

```mermaid
flowchart TD
    Event["System Event / Exception in Spring Boot"] --> MaskSecrets["Sanitization Filter:\n- Mask 'Authorization' header\n- Mask database password & Firebase keys\n- Mask personally identifiable phone numbers"]
    
    MaskSecrets --> Logback["SLF4J / Logback Formatter:\n- ISO 8601 UTC Timestamp\n- Thread Name (e.g. [http-nio-8080-exec-1])\n- Log Level: INFO / WARN / ERROR\n- Logger Class Name & Message"]
    
    Logback --> Stdout["Container Standard Output (STDOUT / STDERR)"]
    
    Stdout --> RenderCollector["Render Log Drain / Agent"]
    RenderCollector --> RenderDashboard["Render Live Logs Console (Web UI)"]
    
    subgraph UserFeedback["Client-Facing Feedback"]
        GlobalHandler["GlobalExceptionHandler (@ControllerAdvice)"]
        SanitizedJSON["HTTP Response Body:\n{ 'code': 'ERROR_CODE', 'message': 'User friendly explanation' }\n*No Java stack traces leaked to browser*"]
    end

    Event --> GlobalHandler --> SanitizedJSON
```

---

## Diagram 52: External Service Dependency Diagram

### Beginner Explanation
This diagram summarizes every third-party service Soho Suite relies on to operate in production, and what happens if one of those services experiences an internet outage.

### Technical Explanation
The external service dependency matrix and failure impact analysis:

```mermaid
flowchart TD
    SohoCore["Soho Suite Production Core"]

    subgraph ExternalDeps["External Cloud Services"]
        FBAuth["Google Firebase Authentication\n(Identity & Token Issuance)"]
        NeonPostgres["Neon Serverless PostgreSQL\n(Relational Database)"]
        RenderHost["Render Web Service Cloud\n(Compute & Container Orchestration)"]
        CloudflareHost["Cloudflare Pages CDN\n(Static Asset Delivery)"]
    end

    SohoCore -->|Auth Verification| FBAuth
    SohoCore -->|Relational Persistence| NeonPostgres
    SohoCore -->|Container Runtime| RenderHost
    SohoCore -->|Asset Hosting| CloudflareHost

    subgraph FailureImpact["Degradation & Failure Modes"]
        F1["If Firebase Down:\n- Existing sessions cannot renew tokens\n- New logins blocked\n- Backend returns 401 on token verification"]
        F2["If Neon Down:\n- Read/write operations fail with 500\n- HikariCP pool retries connection\n- Static UI remains viewable with error toast"]
        F3["If Render Down:\n- Backend API unreachable (502 / 504)\n- Frontend displays offline reconnect banner"]
        F4["If Cloudflare Down:\n- Initial web page load fails\n- Mitigated by Cloudflare's 99.99% edge uptime"]
    end

    FBAuth -.-> F1
    NeonPostgres -.-> F2
    RenderHost -.-> F3
    CloudflareHost -.-> F4
```
