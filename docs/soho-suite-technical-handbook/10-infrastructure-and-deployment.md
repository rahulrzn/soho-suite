# 10 — Infrastructure, DevOps & Containerization

> **Handbook Module:** 10 / Infrastructure & Deployment  
> **Source Commit:** `9043d77` on branch `main`  
> **Target Deployment:** Cloudflare Pages (Frontend) + Render Web Service (Backend Docker) + Neon (PostgreSQL)  
> **Related Diagrams:** [Deployment & DevOps Diagrams](diagrams/deployment-devops.md) (Diagrams 41 to 47)  

---

## 1. Production Architecture Overview

### Level 1 — Beginner Explanation
Deploying an application means taking the code running on your private laptop and making it available 24/7 on the internet so customers around the world can use it. 
Soho Suite is designed to run on a **zero-cost, modern cloud stack**:
* The website (frontend) is deployed to **Cloudflare Pages**, which copies our web pages to hundreds of edge data centers worldwide.
* The API (backend) runs inside a **Docker container on Render**, a cloud computing service.
* The database lives on **Neon**, an elastic cloud PostgreSQL provider.
* This setup gives us an enterprise-grade, high-availability architecture while costing \$0/month on free tiers.

### Level 2 — Technical Explanation
The production infrastructure decouples immutable static asset distribution from containerized compute and managed relational storage:

```mermaid
flowchart LR
    Client["Browser Client"] -->|HTTPS / TLS 1.3| CF["Cloudflare Pages (Global Edge CDN)"]
    Client -->|REST API over TLS| Render["Render Web Service (Docker Linux Container)"]
    Render -->|Encrypted JDBC Socket (Port 5432)| Neon[("Neon Serverless PostgreSQL")]
    Client -->|Identity Handshake| FB["Firebase Authentication"]
```

---

## 2. Production Multi-Stage Dockerfile (`backend/Dockerfile`)

*Diagram reference:* [Diagram 43 in diagrams/deployment-devops.md](diagrams/deployment-devops.md#diagram-43-docker-image-build--deployment-flow)

The backend uses a multi-stage Docker build to keep production images tiny, secure, and fast to download:

```dockerfile
# ==========================================
# Stage 1: Build the Spring Boot application
# ==========================================
FROM eclipse-temurin:25-jdk AS builder

WORKDIR /build

# 1. Copy Maven wrapper configuration first for layer caching
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

# 2. Normalize CRLF line endings for Linux execution
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

# 3. Pre-fetch project dependencies offline
RUN ./mvnw dependency:go-offline -B

# 4. Copy backend source code
COPY src/ src/

# 5. Build production executable JAR (skipping test execution inside Docker build)
RUN ./mvnw clean package -DskipTests -B

# 6. Verify exactly one executable JAR was generated and stage to /build/app.jar
RUN set -eu; \
    JAR_COUNT="$(find target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' | wc -l)"; \
    test "$JAR_COUNT" -eq 1; \
    JAR="$(find target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' -print -quit)"; \
    cp "$JAR" /build/app.jar

# ==========================================
# Stage 2: Minimal, secure runtime container
# ==========================================
FROM eclipse-temurin:25-jre

WORKDIR /app

# 1. Create unprivileged system group and user
RUN groupadd -r soho && useradd -r -g soho -d /app -s /sbin/nologin soho

# 2. Copy compiled JAR with unprivileged ownership
COPY --from=builder --chown=soho:soho /build/app.jar /app/app.jar

# 3. Run as non-root user
USER soho

# 4. Default server port (Render dynamically overrides PORT at runtime)
ENV PORT=8080
EXPOSE 8080

# 5. JVM settings for a memory-limited 512MB container
ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=60.0", \
    "-XX:+ExitOnOutOfMemoryError", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", \
    "/app/app.jar"]
```

---

## 3. JVM Container Ergonomics for 512MB RAM Limits

Render's Web Service Free Tier provides **512 MB of total RAM** governed by Linux cgroups. In a standard Java environment, the JVM might assume it has access to the full host machine's RAM and consume 1 GB+, triggering an immediate Out-Of-Memory (OOM) kill by the Linux kernel (`kill -9`).

Soho Suite prevents this using tailored JVM container flags:

1. **`-XX:+UseContainerSupport`:** Directs OpenJDK 25 to read memory limits from `/sys/fs/cgroup/memory` rather than physical hardware.
2. **`-XX:MaxRAMPercentage=60.0`:** 
   $$\text{Max Heap Size} = 512\text{ MB} \times 0.60 = \mathbf{307.2\text{ MB}}$$
3. **Headroom Buffer (~204.8 MB):** Leaves approximately 205 MB of native RAM unallocated to the heap. This space is strictly required for:
   * **Metaspace:** Storing loaded class metadata and annotations (~80–100 MB).
   * **Thread Stacks:** Memory allocated per thread (1 MB per OS thread $\times$ ~30 threads $\approx$ 30 MB).
   * **Garbage Collector Overhead:** Bookkeeping memory for G1 / Serial GC.
   * **Direct Byte Buffers:** In-memory network buffers used by embedded Tomcat and JDBC sockets.
4. **`-XX:+ExitOnOutOfMemoryError`:** Instructs the JVM to exit immediately if heap exhaustion occurs, enabling Render's container supervisor to restart a healthy, fresh instance within seconds instead of hanging.

---

## 4. Production Security & `.dockerignore`

To prevent accidental leakage of developer credentials or sensitive files into the compiled Docker image, `backend/.dockerignore` excludes:
* Build outputs: `target/`, `*.class`
* Local environment files: `.env`, `.env.*`
* Secret credentials: `*firebase*.json`, `service-account*.json`, `*.key`, `*.pem`
* IDE metadata: `.vscode/`, `.idea/`, `*.iml`
* Git metadata: `.git/`, `.gitignore`
* System logs: `*.log`, `*.tmp`

---

## 5. Free-Tier Hosting Dynamics & Cold Starts

*Diagram reference:* [Diagram 47 in diagrams/deployment-devops.md](diagrams/deployment-devops.md#diagram-47-failure--recovery-flow-free-tier-hosting-dynamics)

When running on Render's free tier, engineers must understand two key behaviors:
1. **The 15-Minute Sleep Cycle:** If no incoming HTTP requests arrive for 15 consecutive minutes, Render pauses the container to free compute resources.
2. **Cold Start Latency (40–60 seconds):** When the next request arrives, Render spins the container back up. The user's initial request may take 40–50 seconds while the container pulls, boots Java 25, runs Flyway checks, and binds to the dynamic port.
3. **Keep-Alive Recommendation:** In production, teams can configure a free health-check ping (e.g. UptimeRobot or cron) hitting a lightweight public route every 10 minutes to keep the container continuously warm.

---

## 6. Local Development vs. Production Topology

*Diagram reference:* [Diagram 45 in diagrams/deployment-devops.md](diagrams/deployment-devops.md#diagram-45-local-development-architecture)

| Architectural Dimension | Local Development Environment | Production Cloud Deployment |
| :--- | :--- | :--- |
| **Frontend Runtime** | Vite Dev Server with HMR (`localhost:5173`) | Cloudflare Pages Global Edge CDN |
| **API Target** | Proxied `/api` -> `http://localhost:8080` | `https://<backend>.onrender.com` |
| **Backend Runtime** | Spring Boot CLI (`./mvnw spring-boot:run`) | Docker Container (`eclipse-temurin:25-jre`) |
| **Database** | Docker Desktop PostgreSQL (`localhost:5432`) | Neon Managed Serverless PostgreSQL (TLS) |
| **Port Binding** | Fixed: `8080` | Dynamically injected: `${PORT}` |
| **Configuration** | Local `.env` file | Render Cloud Environment Variables |

---

*Continue reading:* [11 — Testing and Quality](11-testing-and-quality.md)
