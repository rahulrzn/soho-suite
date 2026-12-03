# 13 — Operations, Runbooks & Troubleshooting Guide

> **Handbook Module:** 13 / Operations & Troubleshooting  
> **Source Commit:** `9043d77` on branch `main`  
> **Related Diagrams:** [Operational Diagrams](diagrams/operations.md) (Diagrams 48 to 52)  

---

## 1. Operational Philosophy

### Level 1 — Beginner Explanation
No matter how well-tested an application is, things can occasionally go wrong: an internet cable might hiccup, an owner might upload a file with the wrong column titles, or a server might run out of memory. 
A good software engineer doesn't panic when an error occurs—they follow an **operational runbook**. This guide explains what every common error message means and provides exact, step-by-step instructions for fixing it.

### Level 2 — Technical Explanation
This operational guide provides diagnostic procedures, symptom analysis, root-cause identification, and remediation steps for the most common errors encountered in local development and production cloud deployment.

---

## 2. Common Errors & Resolution Runbooks

### Runbook 1: HTTP 401 — "Email verification is required"
* **Symptom:** The user can log in to Firebase, but all dashboard API calls fail with `401 UNAUTHORIZED`.
* **Root Cause:** Soho Suite enforces `FirebaseEmailPolicy`. The user created an account but has not clicked the confirmation link sent to their email inbox (`user.emailVerified == false`).
* **Resolution:**
  1. Have the user check their email inbox (and spam folder) for the verification link from Firebase.
  2. The user clicks the link to confirm ownership.
  3. The user returns to Soho Suite, logs out, and logs in again to refresh their token claims.

---

### Runbook 2: CORS Error — "Blocked by CORS policy: No 'Access-Control-Allow-Origin' header"
* **Symptom:** In the browser developer console (F12), network requests fail with a red CORS policy block.
* **Root Cause:** The frontend domain (e.g. `https://soho-suite.pages.dev`) is not listed in the backend's `${CORS_ALLOWED_ORIGINS}` environment variable.
* **Resolution:**
  1. Open the Render Dashboard for the backend service.
  2. Navigate to **Environment -> Environment Variables -> CORS_ALLOWED_ORIGINS**.
  3. Ensure the exact URL of your frontend is listed (comma-separated, without trailing slashes):
     ```text
     CORS_ALLOWED_ORIGINS=https://your-app.pages.dev,https://app.yourdomain.com
     ```
  4. Trigger a service redeployment.

---

### Runbook 3: HTTP 409 — "IDEMPOTENCY_CONFLICT"
* **Symptom:** While uploading a dataset, the user receives an alert: "Idempotency conflict detected".
* **Root Cause:** The client submitted a request using an `Idempotency-Key` that was previously used for a different file upload (SHA-256 hash mismatch).
* **Resolution:**
  * In the UI, click "Reset & Start New Import". This instructs the frontend to discard the cached key and generate a fresh UUID for the new file.

---

### Runbook 4: Maven Build Fails — "Could not find a valid Docker environment"
* **Symptom:** Running `./mvnw test` fails during `BackendApplicationTests` with an illegal state exception about Docker.
* **Root Cause:** Testcontainers requires Docker to spin up the temporary `postgres:16-alpine` database. Docker Desktop was not running on the host machine.
* **Resolution:**
  1. Start Docker Desktop on Windows.
  2. Verify that Docker is running by typing `docker ps` in your terminal.
  3. Re-run `./mvnw test`.

---

### Runbook 5: Container Cold Start (40–50 Second Delays)
* **Symptom:** The first request to Soho Suite after a period of quiet takes ~50 seconds to load.
* **Root Cause:** Render Free Tier spins down inactive containers after 15 minutes of zero traffic.
* **Resolution:**
  * This is standard free-tier behavior. To keep the container permanently warm without upgrading to a paid plan, configure a free monitor (like UptimeRobot) to send an HTTP GET request to `GET /api/businesses` every 10 minutes.

---

### Runbook 6: Out-Of-Memory (OOM) Container Kill (Exit Code 137)
* **Symptom:** The backend container suddenly reboots with `Exit code 137`.
* **Root Cause:** The total container memory exceeded Render's 512 MB cgroup limit.
* **Resolution:**
  1. Verify that `backend/Dockerfile` has `-XX:MaxRAMPercentage=60.0` configured (allocating ~307 MB for heap and leaving ~205 MB for native memory/threads).
  2. Ensure large datasets do not exceed 20,000 rows or 5 MB.
  3. Check that `-XX:+ExitOnOutOfMemoryError` is enabled so Render automatically restarts a fresh instance immediately upon memory exhaustion.

---

### Runbook 7: Flyway Schema Checksum Mismatch
* **Symptom:** Backend fails to boot with `FlywayException: Validate failed: Migrations have failed validation`.
* **Root Cause:** An existing SQL migration file (e.g. `V5__add_dataset_imports.sql`) was modified after it had already been applied to the database, altering its cryptographic checksum.
* **Resolution:**
  * **Never modify an already-committed migration file.**
  * Always create a new versioned migration (e.g. `V13__fix_column_constraint.sql`) to make schema changes.
  * In local development only, you can run `./mvnw flyway:repair` to update the checksum table if an accidental whitespace change occurred.

---

*Continue reading:* [14 — Technical Decisions and Gaps](14-technical-decisions-and-gaps.md)
