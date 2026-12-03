# 12 — Configuration & Environment Reference

> **Handbook Module:** 12 / Configuration & Environment  
> **Source Commit:** `9043d77` on branch `main`  
> **Templates:** `.env.example`, `backend/.env.example`, `frontend/.env.example`  
> **Security Rule:** This document contains variable names and templates only. Never commit real credentials or secret values.  

---

## 1. Overview and Security Hygiene

### Level 1 — Beginner Explanation
Every house needs keys, but you don't paint your door lock combination on the front lawn. In software development, your database passwords, secret keys, and cloud addresses are called **environment variables**. They are kept in private configuration files (`.env`) on your personal computer or typed into private settings panels in your cloud dashboard. They are strictly excluded from Git using `.gitignore` and `.dockerignore`.

### Level 2 — Technical Explanation
Soho Suite adopts the Twelve-Factor App methodology for configuration management. Configuration is strictly decoupled from code and injected via environment variables at runtime.

```mermaid
flowchart LR
    subgraph FrontendConfig["Frontend (Vite Build-Time)"]
        FE[".env / Cloudflare Pages\n- VITE_FIREBASE_* (Public Web Keys)\n- VITE_API_BASE_URL (Target Backend)"]
    end

    subgraph BackendConfig["Backend (Render Runtime)"]
        BE["Environment / Secret Files\n- DB_URL, DB_USERNAME, DB_PASSWORD\n- GOOGLE_APPLICATION_CREDENTIALS\n- CORS_ALLOWED_ORIGINS\n- PORT (Dynamic)"]
    end

    FE -->|Compiled into Client Bundle| WebApp["Browser SPA"]
    BE -->|Injected into Container Environment| SpringBoot["Spring Boot JVM"]
```

---

## 2. Frontend Environment Variables (`frontend/.env.example`)

Configured in Cloudflare Pages build settings or local `frontend/.env`:

| Variable Name | Required? | Example Value Format | Purpose & Description |
| :--- | :---: | :--- | :--- |
| `VITE_FIREBASE_API_KEY` | Yes | `AIzaSyD-ExampleKey` | Public web API key identifying the Firebase client project. |
| `VITE_FIREBASE_AUTH_DOMAIN` | Yes | `my-app.firebaseapp.com` | OAuth redirection domain for Google authentication. |
| `VITE_FIREBASE_PROJECT_ID` | Yes | `my-app-12345` | Unique Google Cloud project identifier. |
| `VITE_FIREBASE_STORAGE_BUCKET` | Optional | `my-app.firebasestorage.app` | Default Cloud Storage bucket for asset storage. |
| `VITE_FIREBASE_MESSAGING_SENDER_ID`| Optional | `1029384756` | Cloud Messaging identifier. |
| `VITE_FIREBASE_APP_ID` | Yes | `1:1029:web:abcdef` | Client app registration ID inside Firebase Console. |
| `VITE_FIREBASE_MEASUREMENT_ID` | Optional | `G-XXXXXXXXXX` | Google Analytics 4 tracking identifier. |
| `VITE_API_BASE_URL` | Yes | `https://api.yourdomain.com` | Target Spring Boot backend URL. Must be an absolute HTTP(S) URL without query strings or trailing slashes. |

---

## 3. Backend Environment Variables (`backend/.env.example`)

Configured in Render Web Service environment settings or local `backend/.env`:

| Variable Name | Required? | Example Value Format | Purpose & Description |
| :--- | :---: | :--- | :--- |
| `PORT` | Auto | `8080` or `10000` | Port on which the Spring Boot embedded Tomcat binds. Provided automatically by Render. |
| `DB_URL` | Yes | `jdbc:postgresql://<host>:5432/<db>?sslmode=require` | PostgreSQL JDBC connection URL. In production with Neon, SSL mode must be set to `require`. |
| `DB_USERNAME` | Yes | `soho_user` | Database user account name. |
| `DB_PASSWORD` | Yes | `SecureSecretPassword123` | Database user password. |
| `FIREBASE_PROJECT_ID` | Yes | `my-app-12345` | Must match the Google Cloud Project ID used by the client. |
| `GOOGLE_APPLICATION_CREDENTIALS` | Yes | `/etc/secrets/firebase-service-account.json` | Absolute path on the host container pointing to the Firebase service-account JSON key file. |
| `CORS_ALLOWED_ORIGINS` | Yes | `https://app.yourdomain.com,https://soho-suite.pages.dev` | Comma-separated list of allowed frontend origins permitted to call the API. |

---

## 4. Spring Boot `application.properties` Mapping

Located in `backend/src/main/resources/application.properties`:

```properties
spring.application.name=backend
sohosuite.security.cors.allowed-origins=${CORS_ALLOWED_ORIGINS:}
server.port=${PORT:8080}
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/sohosuite}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=none
spring.jpa.show-sql=false
spring.flyway.enabled=true
spring.flyway.schemas=public
spring.flyway.default-schema=public
spring.flyway.baseline-on-migrate=false
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=6MB
sohosuite.datasets.max-file-bytes=5242880
sohosuite.datasets.max-rows=20000
sohosuite.datasets.max-columns=100
```

---

## 5. How to Configure Secrets in Render Web Service

When deploying the backend container to Render:
1. **Environment Variables:** Navigate to **Dashboard -> Soho Suite Backend -> Environment -> Add Environment Variable**. Enter `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `FIREBASE_PROJECT_ID`, and `CORS_ALLOWED_ORIGINS`.
2. **Secret Files (For Firebase Service Account):**
   * Download your private service-account key JSON from **Firebase Console -> Project Settings -> Service accounts -> Generate new private key**.
   * In Render, navigate to **Environment -> Secret Files -> Add Secret File**.
   * File Name: `firebase-service-account.json`.
   * Render automatically saves this secret file at `/etc/secrets/firebase-service-account.json`.
   * In Environment Variables, set:
     ```text
     GOOGLE_APPLICATION_CREDENTIALS = /etc/secrets/firebase-service-account.json
     ```

---

*Continue reading:* [13 — Operations and Troubleshooting](13-operations-and-troubleshooting.md)
