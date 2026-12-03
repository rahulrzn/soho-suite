# 15 — Engineering & Business Domain Glossary

> **Handbook Module:** 15 / Glossary  
> **Source Commit:** `9043d77` on branch `main`  
> **Target Audience:** Beginners, full-stack engineers, students, and domain specialists  

---

### ACID
* **Beginner:** A guarantee that database transactions are completely safe. If your computer turns off in the middle of saving an order, the database won't leave half-written corrupt data.
* **Technical:** Atomicity, Consistency, Isolation, Durability. Guarantees provided by PostgreSQL relational transactions managed via Spring's `@Transactional` annotations.

---

### Average Order Value (AOV)
* **Beginner:** How much the average customer spends every time they make a purchase at your store.
* **Technical:** A financial KPI calculated in `SalesMetricsCalculator.java` by dividing total gross revenue by total distinct transaction count.

---

### Bearer Token
* **Beginner:** A digital wristband issued by Google after you log in. Whenever your browser asks our server for data, it holds up this wristband to prove who you are.
* **Technical:** A security credential transmitted in the HTTP `Authorization: Bearer <TOKEN>` header. Soho Suite uses signed RS256 JSON Web Tokens (JWTs) issued by Firebase.

---

### Business Health Score
* **Beginner:** A single number from 0 to 100 that acts like a credit rating for your store's performance, combining your profit margins, sales growth, and data recency.
* **Technical:** A weighted multi-dimensional metric computed by `HealthScoreCalculator.java` requiring at least 3 active factors before generating a score.

---

### C4 Model
* **Beginner:** A way of drawing architecture maps at four different zoom levels: Context (satellite view), Containers (cities), Components (buildings), and Code (rooms).
* **Technical:** Software architecture modeling framework created by Simon Brown dividing documentation into Context, Container, Component, and Code tiers.

---

### cgroup (Control Group)
* **Beginner:** An invisible digital fence created by Linux that limits how much computer memory (RAM) an application is allowed to use.
* **Technical:** Linux kernel feature used by Docker and Render to enforce memory limits (e.g. 512 MB). The JVM is informed of these limits via `-XX:+UseContainerSupport`.

---

### Cold Start
* **Beginner:** The 40–50 second delay when visiting a free cloud app that has been asleep because nobody used it for 15 minutes.
* **Technical:** The time required for a cloud orchestrator (Render) to pull a suspended container image, boot the OpenJDK 25 runtime, run Flyway migrations, and bind to a dynamic port.

---

### CORS (Cross-Origin Resource Sharing)
* **Beginner:** A browser security rule that stops a random malicious website from secretly making requests to your private backend server.
* **Technical:** W3C standard enforced by Spring Security via `CorsFilter`. Origins must be explicitly whitelisted in `${CORS_ALLOWED_ORIGINS}`.

---

### DTO (Data Transfer Object)
* **Beginner:** An envelope used to carry data between the browser and the server, ensuring that internal database secrets are never exposed on the web.
* **Technical:** Plain Java records or classes (e.g. `BusinessResponse.java`, `AnalyticsOverviewResponse.java`) decoupled from underlying JPA entities.

---

### Flyway
* **Beginner:** A digital checklist that applies database updates one-by-one in exact order so everyone on the team has the exact same database structure.
* **Technical:** An open-source database migration tool executing SQL scripts (`V1` to `V12`) tracked in `public.flyway_schema_history`.

---

### Idempotency Key
* **Beginner:** A unique tracking number attached to an upload so that if your internet connection flickers and you click "Submit" twice, the server won't upload the file twice.
* **Technical:** A client-generated UUID sent in the `Idempotency-Key` HTTP header. Reusing a key with identical file bytes returns the existing preview; reusing it with different bytes returns `409 IDEMPOTENCY_CONFLICT`.

---

### JWT (JSON Web Token)
* **Beginner:** A compact, tamper-proof digital badge containing your user ID and verified email status, signed with a cryptographic stamp.
* **Technical:** RFC-7519 open standard string composed of Base64Url-encoded header, payload claims, and a digital signature.

---

### Metaspace
* **Beginner:** The section of memory where Java stores its rulebook of what classes and methods exist in the program.
* **Technical:** Native, off-heap memory in OpenJDK holding class metadata, bytecode, and annotations. Soho Suite reserves ~205 MB of native container RAM to accommodate Metaspace alongside thread stacks.

---

### Modular Monolith
* **Beginner:** A software design where all parts of an application live in one codebase, but are kept in neat, separate folders so they don't get tangled up.
* **Technical:** An architectural style where distinct domain modules (`user`, `business`, `dataset`, `analytics`, `inventory`, `expense`) are packaged in a single deployable unit while maintaining strict boundaries.

---

### Multi-Tenancy
* **Beginner:** An apartment building where thousands of different families (businesses) live under one roof, but each family has their own locked private door.
* **Technical:** Software architecture allowing multiple independent business accounts to share the same database and compute instances with logical isolation enforced by `business_id` scoping.

---

### OOM (Out Of Memory)
* **Beginner:** What happens when an application tries to eat more memory than the computer has, causing the operating system to shut it down.
* **Technical:** Linux kernel Out-Of-Memory Killer terminating a container process (Exit Code 137). Prevented by setting `-XX:MaxRAMPercentage=60.0`.

---

### RBAC (Role-Based Access Control)
* **Beginner:** Giving different keys to different employees: the Owner has master keys, Managers can manage inventory, and Viewers can only look at charts.
* **Technical:** Access control mechanism categorizing users into `OWNER`, `MANAGER`, and `VIEWER` in `public.business_membership`.

---

### Recharts
* **Beginner:** The software tool that turns raw numbers into interactive, animated charts and line graphs on your screen.
* **Technical:** A declarative React chart library built with SVG elements and React components.

---

### RFC-7807
* **Beginner:** A standardized international rulebook for writing clear, consistent error messages on the internet.
* **Technical:** IETF specification for "Problem Details for HTTP APIs", producing JSON payloads containing `code`, `message`, and field-specific error maps.

---

### RS256
* **Beginner:** A high-security mathematical signature algorithm used by Google to sign your login badges so nobody can forge them.
* **Technical:** Asymmetric cryptographic algorithm (RSA Signature with SHA-256) where Google signs JWTs with a private key and Soho Suite verifies them with Google's public certs.

---

### Testcontainers
* **Beginner:** A test tool that creates a temporary real database inside Docker, runs 124 tests, and throws it away when finished.
* **Technical:** A Java library supporting JUnit tests by providing lightweight, throwaway instances of Docker containers running PostgreSQL.

---

### XXE (XML External Entity)
* **Beginner:** A security attack where a hacker uploads a sneaky Excel file designed to trick the server into reading private files.
* **Technical:** An XML injection vulnerability mitigated in `DatasetFileParser.java` by completely disabling DTD processing and external entity resolution.

---

*Return to:* [Handbook Table of Contents (README)](README.md)
