# Soho Suite — DevOps & Deployment Diagrams

> **Handbook Section:** Diagrams / Deployment & DevOps  
> **Source Commit:** `9043d77` on branch `main`  
> **Applicable Environments:** Production (Cloudflare Pages, Render, Neon), Local Development (Vite, Spring Boot, Docker Desktop)  

This document contains infrastructure blueprints, CI/CD deployment mechanics, container build pipelines, environment variable flows, and failure recovery dynamics for Soho Suite.

---

## Diagram 41: Production Deployment Architecture

### Beginner Explanation
Where does Soho Suite actually live on the internet?
- The website files (HTML, JavaScript, and CSS) are hosted on **Cloudflare Pages**, a super-fast global network that delivers the screens to your phone or computer in milliseconds.
- The brain of the app (the Spring Boot backend) runs inside a **Docker container on Render**, a cloud hosting platform.
- The digital filing cabinet (the PostgreSQL database) lives on **Neon**, a managed cloud database.
- User sign-in is managed by **Google Firebase**.

### Technical Explanation
The production infrastructure topology decouples static presentation assets from stateful compute and managed relational storage:

```mermaid
flowchart TD
    subgraph GlobalUsers["Global End Users"]
        BrowserMobile["Mobile Web Client"]
        BrowserDesktop["Desktop Browser Client"]
    end

    subgraph EdgeCDN["Cloudflare Edge Network (Global CDN)"]
        CFPages["Cloudflare Pages Web Hosting\n- Serves Vite React 19 Build Artifacts\n- HTTP/3 & TLS 1.3 Termination\n- Custom Domain Routing"]
    end

    subgraph AuthCloud["Google Identity Platform"]
        FirebaseAuth["Firebase Authentication Service\n- Identity Verification\n- Public Key Signing Infrastructure"]
    end

    subgraph ComputeCloud["Render Web Service (US-East Region)"]
        RenderLB["Render Cloud Load Balancer / Reverse Proxy\n- Terminates Incoming HTTPS\n- Dynamically Assigns PORT (e.g. 10000)\n- Free Tier: Inactive Sleep after 15m"]
        
        subgraph DockerContainer["Docker Runtime Container (eclipse-temurin:25-jre)"]
            JVM["OpenJDK 25 HotSpot JVM\n- Flags: -XX:MaxRAMPercentage=60.0 (~307MB Heap)\n- User: 'soho' (Non-Root UID 1000)\n- Spring Boot 4.1.1 Embedded Tomcat"]
        end
        
        RenderLB -->|Reverse Proxy HTTP to PORT| JVM
    end

    subgraph DatabaseCloud["Neon Serverless PostgreSQL Cloud"]
        NeonProxy["Neon Connection Pooler / Proxy (pgBouncer / SNI)"]
        PostgresEngine[("PostgreSQL 16 Engine\n- Encrypted Storage (AES-256)\n- Auto-Scaling Storage")]
        NeonProxy --> PostgresEngine
    end

    BrowserMobile -->|1. HTTPS Request for Web Assets| CFPages
    BrowserDesktop -->|1. HTTPS Request for Web Assets| CFPages
    
    BrowserMobile -->|2. Sign-In / Token Refresh| FirebaseAuth
    BrowserDesktop -->|2. Sign-In / Token Refresh| FirebaseAuth
    
    BrowserMobile -->|3. API Calls (Authorization: Bearer <JWT>)| RenderLB
    BrowserDesktop -->|3. API Calls (Authorization: Bearer <JWT>)| RenderLB
    
    JVM -->|4. Cryptographic Public Key Lookup| FirebaseAuth
    JVM -->|5. HikariCP JDBC Pool over TLS (Port 5432)| NeonProxy
```

---

## Diagram 42: CI/CD Deployment Workflow

### Beginner Explanation
How does new code get released to the live website? When an engineer saves and pushes new code to GitHub, webhooks automatically notify Cloudflare and Render:
- Cloudflare compiles the frontend and updates the live website within 60 seconds.
- Render triggers a multi-stage Docker build, compiles the Java backend, verifies that exactly one JAR file was created, and starts the new container with zero manual server configuration.

### Technical Explanation
The continuous integration and continuous deployment (CI/CD) pipelines are driven by GitHub repository push triggers:

```mermaid
sequenceDiagram
    autonumber
    actor Dev as Software Engineer
    participant Git as GitHub (rahulrzn/soho-suite)
    participant CF as Cloudflare Pages CI/CD
    participant Render as Render Web Service CI/CD
    participant Docker as Render Docker Builder

    Dev->>Git: git push origin main
    
    par Frontend Deployment Webhook
        Git->>CF: Webhook: Commit Trigger on main
        CF->>CF: Clone repository
        CF->>CF: cd frontend && npm install && npm run build
        CF->>CF: Deploy static output (dist/) across global edge nodes
        CF-->>Dev: Frontend live on https://<app>.pages.dev
    and Backend Deployment Webhook
        Git->>Render: Webhook: Commit Trigger on main
        Render->>Docker: cd backend && docker build -t backend:latest .
        Docker->>Docker: Stage 1 (JDK 25): ./mvnw clean package -DskipTests
        Docker->>Docker: Verify exactly 1 JAR generated
        Docker->>Docker: Stage 2 (JRE 25): Copy JAR & set non-root user
        Docker->>Render: Build complete (Image tagged)
        Render->>Render: Stop previous container -> Start new container
        Render->>Render: Run Flyway DB migrations on boot
        Render-->>Dev: Backend live on https://<app>.onrender.com
    end
```

---

## Diagram 43: Docker Image Build & Deployment Flow

### Beginner Explanation
This diagram shows how our `Dockerfile` builds the backend container. It uses a smart 2-stage process:
- **Stage 1 (The Workshop):** Uses a heavy Java 25 development kit (JDK) to download libraries and compile the code into a runnable `.jar` file.
- **Stage 2 (The Clean Delivery Van):** Throws away the heavy compiler and copies only the finished `.jar` file into a tiny, lightweight Java runtime (JRE) container, running as a safe non-root user named `soho`.

### Technical Explanation
Multi-stage build mechanics specified in `backend/Dockerfile`:

```mermaid
flowchart TD
    subgraph Stage1["Stage 1: Builder (eclipse-temurin:25-jdk)"]
        Base1["FROM eclipse-temurin:25-jdk AS builder\nWORKDIR /build"]
        CopyPom["COPY .mvn/ .mvn/\nCOPY mvnw pom.xml ./"]
        NormalizeCRLF["RUN sed -i 's/\r$//' mvnw && chmod +x mvnw"]
        Offline["RUN ./mvnw dependency:go-offline -B\n(Prefetches Maven dependencies for layer caching)"]
        CopySrc["COPY src/ src/"]
        BuildJar["RUN ./mvnw clean package -DskipTests -B"]
        ValidateJar["RUN validate exactly 1 JAR in target/ & cp to /build/app.jar"]
        
        Base1 --> CopyPom --> NormalizeCRLF --> Offline --> CopySrc --> BuildJar --> ValidateJar
    end

    subgraph Stage2["Stage 2: Production Runtime (eclipse-temurin:25-jre)"]
        Base2["FROM eclipse-temurin:25-jre\nWORKDIR /app"]
        CreateUser["RUN groupadd -r soho && useradd -r -g soho -d /app -s /sbin/nologin soho"]
        CopyArtifact["COPY --from=builder --chown=soho:soho /build/app.jar /app/app.jar"]
        SwitchUser["USER soho"]
        ConfigEnv["ENV PORT=8080\nEXPOSE 8080"]
        Entrypoint["ENTRYPOINT ['java', '-XX:+UseContainerSupport', '-XX:MaxRAMPercentage=60.0', '-XX:+ExitOnOutOfMemoryError', '-jar', '/app/app.jar']"]
        
        Base2 --> CreateUser --> CopyArtifact --> SwitchUser --> ConfigEnv --> Entrypoint
    end

    ValidateJar -->|Staged app.jar| CopyArtifact
```

---

## Diagram 44: Environment-Variable and Configuration Flow

### Beginner Explanation
Secrets (like database passwords and private keys) should never be written directly into the code. This diagram shows how safe variable names are passed into the frontend and backend when starting up, keeping secrets secure.

### Technical Explanation
Environment variable topology separating public build-time frontend variables from runtime backend secrets:

```mermaid
flowchart LR
    subgraph FrontendVars["Frontend Environment (Build-Time via Vite)"]
        FE1["VITE_FIREBASE_API_KEY (Public Key)"]
        FE2["VITE_FIREBASE_AUTH_DOMAIN (Domain)"]
        FE3["VITE_FIREBASE_PROJECT_ID (Project ID)"]
        FE4["VITE_API_BASE_URL (Target Backend Domain)"]
    end

    subgraph BackendVars["Backend Environment (Render Runtime Injection)"]
        BE1["PORT (Provided dynamically by Render)"]
        BE2["DB_URL (Neon PostgreSQL JDBC URL with sslmode=require)"]
        BE3["DB_USERNAME (Database user)"]
        BE4["DB_PASSWORD (Database secret password)"]
        BE5["FIREBASE_PROJECT_ID (Firebase project identifier)"]
        BE6["GOOGLE_APPLICATION_CREDENTIALS (/etc/secrets/firebase-service-account.json)"]
        BE7["CORS_ALLOWED_ORIGINS (Comma-separated allowed domains)"]
    end

    subgraph AppProperties["Spring Boot application.properties"]
        Map1["server.port = ${PORT:8080}"]
        Map2["spring.datasource.url = ${DB_URL}"]
        Map3["spring.datasource.username = ${DB_USERNAME}"]
        Map4["spring.datasource.password = ${DB_PASSWORD}"]
        Map5["sohosuite.security.cors.allowed-origins = ${CORS_ALLOWED_ORIGINS:}"]
    end

    BackendVars --> AppProperties
```

---

## Diagram 45: Local Development Architecture

### Beginner Explanation
When developing on your own computer (offline), you don't need to deploy to the cloud. You run PostgreSQL inside Docker Desktop on your PC, start the Spring Boot server in VS Code, and run Vite for the frontend. Vite automatically forwards any `/api` requests to your local backend on port 8080.

### Technical Explanation
The local workstation topology on Windows 11 with VS Code:

```mermaid
flowchart TD
    subgraph DevMachine["Local Machine: Windows 11 / VS Code"]
        subgraph Terminal1["Terminal 1: Frontend Dev Server"]
            ViteDev["Vite Dev Server (Port: 5173)\nCommand: npm run dev\nAuto-reloading (HMR)\nProxy: /api -> http://localhost:8080"]
        end

        subgraph Terminal2["Terminal 2: Backend Dev Server"]
            SpringDev["Spring Boot (Port: 8080)\nCommand: ./mvnw spring-boot:run\nJDK 25 Active\nProfile: Local Dev (.env)"]
        end

        subgraph LocalDocker["Docker Desktop (WSL2 Engine)"]
            LocalPG[("PostgreSQL 16 Container\nPort: 5432\nDatabase: sohosuite\nUser: postgres / Password: local_dev")]
        end

        subgraph FirebaseCloud["Google Cloud Identity"]
            FBDev["Firebase Project Auth Console\n(Real credentials or Firebase Auth Emulator)"]
        end
    end

    Browser["Local Browser (http://localhost:5173)"] --> ViteDev
    ViteDev -->|Reverse Proxies /api| SpringDev
    SpringDev -->|JDBC localhost:5432| LocalPG
    Browser -->|Direct Auth Tokens| FBDev
    SpringDev -->|Verifies Token Signature| FBDev
```

---

## Diagram 46: Production Request Flow (Browser to Database)

### Beginner Explanation
This diagram traces the full journey of a user clicking "Save Profile":
1. Browser creates an encrypted HTTPS request.
2. Cloudflare or Render catches the request at the edge.
3. Render terminates the SSL encryption and hands it to the Docker container.
4. Embedded Tomcat receives the request, Spring Security verifies the token, and Spring Boot updates PostgreSQL over an encrypted database channel.

### Technical Explanation
End-to-end network hop analysis for a production REST invocation:

```mermaid
sequenceDiagram
    autonumber
    actor User as Client Web Browser
    participant DNS as Cloudflare DNS
    participant RenderEdge as Render Edge Proxy (TLS 1.3 Termination)
    participant Container as Docker Container (Port 8080)
    participant Tomcat as Embedded Tomcat Server
    participant Spring as Spring Boot Security & Controller
    participant Neon as Neon PostgreSQL Proxy
    participant DB as Postgres Relational Core

    User->>DNS: Resolve api.yourdomain.com
    DNS-->>User: Render Load Balancer Anycast IP
    
    User->>RenderEdge: TLS 1.3 Handshake + HTTPS POST /api/users/me\n[Host: api.yourdomain.com, Authorization: Bearer <TOKEN>]
    RenderEdge->>RenderEdge: Decrypt TLS & inspect routing headers
    RenderEdge->>Container: Forward plain HTTP over internal virtual network to $PORT
    
    Container->>Tomcat: Accept TCP socket connection
    Tomcat->>Spring: Invoke SecurityFilterChain & DispatcherServlet
    Spring->>Spring: Verify token & execute service method
    
    Spring->>Neon: TLS Handshake + JDBC query on port 5432
    Neon->>DB: Execute SQL within transaction block
    DB-->>Neon: Commit transaction & return row
    Neon-->>Spring: JDBC ResultSet
    
    Spring-->>Tomcat: HTTP 200 OK + JSON Body
    Tomcat-->>RenderEdge: HTTP 200 OK
    RenderEdge-->>User: Encrypted TLS response delivered to browser
```

---

## Diagram 47: Failure & Recovery Flow (Free-Tier Hosting Dynamics)

### Beginner Explanation
Because Soho Suite is designed to be super affordable, it can run on free-tier hosting (like Render Free Tier). However, free tier servers go to sleep after 15 minutes of inactivity to save electricity. This diagram shows what happens when a user visits a sleeping app: the user sees a brief loading screen while the server wakes up (called a "cold start"), and once awake, the server resumes normal lightning-fast operations.

### Technical Explanation
State machine illustrating Render Web Service Free Tier sleep/wake cycles and JVM container recovery under memory constraints:

```mermaid
stateDiagram-v2
    [*] --> ActiveState: Application Deployed & Traffic Flowing
    
    state ActiveState {
        AcceptTraffic: Handling Requests with <50ms latency
        MemoryMonitoring: JVM Heap stays within ~307MB limit (60% of 512MB)
    }
    
    ActiveState --> IdleState: 15 Minutes Pass With Zero Incoming HTTP Requests
    
    state IdleState {
        RenderSpinDown: Render halts container execution to conserve compute
        ZeroRAM: Container state suspended
    }
    
    IdleState --> ColdStart: New User Requests Application (GET /api/...)
    
    state ColdStart {
        RenderSpinUp: Render starts new container instance (~40-60s)
        JVMInit: Java 25 JVM boots, Flyway validates migrations
        ReadinessProbe: Server binds to dynamic $PORT
    }
    
    ColdStart --> ActiveState: Server Ready -> Request Completed
    
    state OOMRecovery {
        HighMemory: Container reaches 512MB total memory
        ExitOnError: -XX:+ExitOnOutOfMemoryError triggers immediate clean exit
        RenderRestart: Render orchestrator automatically restarts a fresh container
    }
    
    ActiveState --> OOMRecovery: Memory Spike / Out of Memory
    OOMRecovery --> ActiveState: Clean restart completed
```
