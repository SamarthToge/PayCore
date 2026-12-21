# PayCore

A multi-module fintech project spanning **Personal Finance Tracking (Phase 1)** and a **Closed-Loop Digital Wallet architecture (Phase 2)** — built around a decoupled **Spring Boot Auth Server**, **Spring Boot Main API**, and **React** frontend.

> **Project Status:** The **Authentication & Token Rotation Service** (`Authentication/auth-backend` + `Authentication/auth-frontend`) and **Product/Database/API/UI specifications** (`docs/`) are implemented. The domain `Backend/` and `Frontend/` modules are initialized scaffolds ready for Phase 1 & Phase 2 feature build-out.

---

## Architecture

```mermaid
flowchart LR
    Client["React Client<br/>(auth-frontend / Frontend)"] -->|Credentials + Refresh Cookie| Auth["Auth Server (Spring Boot :8081)<br/>JWT Access + JTI Refresh Rotation"]
    Client -->|Authorization: Bearer JWT| Main["Main Business Server (Spring Boot)<br/>Finance & Wallet APIs"]
    Auth --> DB[("MySQL<br/>Users, RefreshTokens, Roles")]
    Main --> DB
```

Full architectural notes and diagrams are available in [`docs/Architecture/auth-architecture.md`](./docs/Architecture/auth-architecture.md).

---

## What's Implemented vs. Planned

### Implemented (`Authentication/`)
- **Spring Boot Auth Server (`Java 21`, Spring Security, `jjwt 0.13.0`, MySQL):**
  - User registration, login, and role-based access (`User`, `Role`, `Provider`, `GlobalExceptionHandler`).
  - Short-lived JWT access tokens + database-persisted **`RefreshToken` rotation** with `jti` tracking, revocation flags, and replacement lineage (`replacedByToken`).
  - `HttpOnly` refresh-token cookies (`CookieService`) with configurable `SameSite`, `Secure`, and `Cache-Control: no-store`.
  - Unit & controller tests (`UserControllerTest`, `UserServiceImpTest`).
- **React Auth Frontend (`Vite` + `React`):**
  - Signup, Login, User, and Admin views wired to the Auth API (`src/services/api.js`).

### Specifications & Scaffolds (`docs/`, `Backend/`, `Frontend/`)
- **Specs:** [`docs/PRD.md`](./docs/PRD.md), [`docs/DBDesign.md`](./docs/DBDesign.md), [`docs/REST-APIs.md`](./docs/REST-APIs.md), and UI prototypes in [`docs/UI-UX-Design/`](./docs/UI-UX-Design/).
- **Planned Phase 1 (Personal Finance):** Income/expense tracking, loans/borrow ledger, savings goals, recurring subscriptions, receipt/UPI scan ingestion.
- **Planned Phase 2 (Closed-Loop Wallet):** Razorpay test-mode top-up, internal transfers, double-entry ledger, idempotency keys, pessimistic/optimistic locking, Redis rate limiting, and admin reconciliation.

---

## Auth API Endpoints (`Authentication/auth-backend`)

| Method | Endpoint | Purpose |
| :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | Authenticate user, return JWT access token & attach `HttpOnly` refresh cookie |
| `POST` | `/api/v1/auth/refresh` | Validate refresh JWT + DB `jti`, revoke old token, issue rotated pair |
| `POST` | `/api/v1/auth/logout` | Revoke refresh session and clear cookie |
| `GET/POST/PUT/DELETE` | `/api/v1/users/**` | Role-protected user management endpoints |

---

## Engineering Decisions & Trade-offs

- **Dedicated Auth Server vs. Monolithic Auth:** Separating `auth-backend` on port `8081` from the main `Backend` keeps credential handling, password hashing, and refresh-token revocation isolated while allowing the business server to verify stateless JWT signatures.
- **Refresh Token Rotation with `jti` Lineage:** Persisting every refresh token's `jti` in MySQL and revoking it upon `/refresh` (`replacedByToken`) mitigates silent replay of stolen refresh tokens, trading a single DB lookup on refresh for revocability.
- **Cookie + Header Split:** Delivering the refresh token in an `HttpOnly` cookie keeps it out of `localStorage` XSS reach while short-lived access tokens stay in memory for `Bearer` calls.

---

## Running the Auth Module Locally

### Prerequisites
- Java 21, Maven, MySQL 8+, Node.js 18+

### 1. Database & Environment Variables

Create the MySQL database `auth_app` and export credentials before running:

```bash
export DB_URL="jdbc:mysql://localhost:3306/auth_app"
export DB_USERNAME="root"
export DB_PASSWORD="your_mysql_password"
export JWT_SECRET="replace-with-at-least-32-character-random-secret"
```

### 2. Start Auth Backend (`:8081`)

```bash
cd Authentication/auth-backend
./mvnw spring-boot:run
```

Run tests:
```bash
cd Authentication/auth-backend
./mvnw test
```

### 3. Start Auth Frontend

```bash
cd Authentication/auth-frontend
npm install
npm run dev
```
