# VibeBoot — AI-Native Java Monolith Scaffold

[简体中文](./README.md) | **English**

A lightweight Java monolith scaffold built for **Vibe Coding (AI-assisted development)** and small-to-medium teams: **zero-ops one-command startup**, **frozen core protection**, **4-file vertical-slice business extensions**, and **automated architecture guardrails**.

---

## Core Features

1. **Zero-Config One-Command Startup**: Ships with embedded H2 (MySQL compatibility mode), Caffeine in-memory cache, and Flyway auto-migration with demo seed data. Boot locally in 30 seconds without installing MySQL or Redis.
2. **Frozen Core + Vertical-Slice Business Isolation**:
   - `backend/src/main/java/io/vibeboot/core/**` and `web/src/core/**` form the frozen core covering authentication, RBAC permissions, `@DataScope` row-level data access, dictionaries, audit logs, and more.
   - `backend/src/main/java/io/vibeboot/modules/<biz>/` and `web/src/modules/<biz>/` are dedicated to business extensions—each new module only needs **4 backend files**: `Entity + Repository + Controller + ModuleSpec`.
3. **Declarative Menu & Permission Auto-Registration**: Implement `ModuleSpec` and the application idempotently syncs menus and button permissions to `sys_menu` and grants them to `SUPER_ADMIN` on startup—no more error-prone hardcoded menu SQL IDs.
4. **Executable AI Standards & Automated Guardrails**: Includes `AGENTS.md`, `ai/skills/`, and ArchUnit tests to guarantee business code never pollutes the core, never misses security annotations, and always uses the standard API response wrapper.
5. **Database-Driven Low-Code Report & BI Engine**:
   - Built-in **BI Studio** featuring **Dataset Management** (`/bi-design/datasets`), **Report Management** (`/bi-design/reports`), and **Dashboard Management** (`/bi-design/dashboards`) with live schema/column inspection, safe read-only SQL, a 3-column 12-grid visual designer, light/dark screen modes, cross-widget filtering, parameterized drill-down, version publish/rollback, and streaming `.xlsx` / CSV exports.
   - Backend `BiSqlGuard` and `SafeQueryEngine` enforce strict JSqlParser AST validation to block unsafe SQL and sensitive tables while automatically injecting row-level `@DataScope` filters at runtime.
6. **Production-Ready Core Suite**:
   - **Profile & Password Security**: Self-service profile editing and password changes (verifying the current password) from the top-right user menu, plus admin password resets in User Management.
   - **Unified Secure File Service**: Built-in `core/file` (extension whitelist, magic-byte validation, path-traversal protection, UUID storage naming, SHA-256 checksums, `nosniff` streaming downloads), reusable `VbFileUpload.vue` component, and File Management UI (`/system/files`).
   - **Generic Business Excel Import/Export**: Built-in `core/excel` (template download, batch import with row-level error details, formula-injection-safe streaming export) with a full reference implementation in the Sample Order module.
   - **Dynamic System Config & Login Lockout**: Built-in `sys_config` (`/system/configs`) supporting real-time updates for site title/subtitle, captcha toggle, minimum password length, and consecutive login failure lockout threshold/duration, plus locked-account badges and one-click unlock in User Management.
   - **Online Sessions & Login Security Logs**: Built-in **Online Sessions** (`/system/sessions` with masked token summaries, client OS/browser parsing, self-kickout protection, and force sign-out) and **Login Logs** (`/system/login-logs` tracking login success, failures, lockouts, manual logouts, and forced kickouts).
   - **Docker Compose Deployment**: Includes `application-prod.yml`, Actuator `/actuator/health` probe, `Dockerfile`, `web/Dockerfile`, `deploy/nginx.conf`, and `docker-compose.yml`.

---

## Tech Stack

- **Backend**: Java 17+ / Spring Boot 3.4 / Spring Data JPA / Flyway / Sa-Token / SpringDoc OpenAPI / H2 (dev) / MySQL & PostgreSQL (prod) / ArchUnit
- **Frontend**: Vue 3 / TypeScript / Vite / Element Plus / Pinia / Vue Router / ECharts / Axios

---

## 3-Minute Quick Start

### Prerequisites
- **JDK 17+** (if your default `JAVA_HOME` points to JDK 8, the dev script attempts to detect a local JDK 17/21 automatically)
- **Maven 3.9+**
- **Node.js 20+** and **npm**

### Start Backend & Frontend Together

```powershell
.\scripts\dev.ps1
# If Windows blocks script execution, run:
powershell -ExecutionPolicy Bypass -File .\scripts\dev.ps1
```

Once running:
- Frontend: http://localhost:5173
- Backend API & Swagger UI: http://localhost:8080/swagger-ui.html
- H2 Console: http://localhost:8080/h2-console (JDBC URL: `jdbc:h2:file:./.data/vibeboot`, username `sa`, empty password)

### Demo Accounts

| Username | Password | Role | Data Scope |
| :--- | :--- | :--- | :--- |
| `admin` | `admin123` | Super Admin (`SUPER_ADMIN`) | All Data (`ALL`) |
| `manager` | `manager123` | Dept Manager (`DEPT_MANAGER`) | Dept & Sub-depts (`DEPT_AND_CHILD`) |
| `demo` | `demo123` | East Sales Rep (`SALES_USER`) | Own Data Only (`SELF`) |
| `alice` | `alice123` | South Sales Rep (`SALES_USER`) | Own Data Only (`SELF`) |
| `bob` | `bob123` | North Sales Rep (`SALES_USER`) | Own Data Only (`SELF`) |
| `charlie` | `charlie123` | West Sales Rep (`SALES_USER`) | Own Data Only (`SELF`) |
| `analyst` | `analyst123` | Data Analyst (`BI_ANALYST`) | All Data (`ALL`) |

### Production Deployment (Docker Compose)

```bash
cp .env.example .env
# Edit .env to set strong database passwords and desired ports
docker compose up -d --build
```

The stack includes `mysql:8.0` (persistent volume), `backend` (non-root JRE 17 image with `/actuator/health` healthcheck), and `web` (Nginx static hosting + `/api/` reverse proxy).

---

## One-Command Verification (Required After AI Edits)

```powershell
.\scripts\verify.ps1
# If Windows blocks script execution, run:
powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1
```

This script automatically runs:
1. Backend compilation, ArchUnit architecture guardrails, Flyway + Hibernate schema validation, and integration tests (`mvn test`)
2. Frontend TypeScript type check (`npm run typecheck`) and production build (`npm run build`)

---

## Example First Prompt for AI

> Read `AGENTS.md` and `ai/skills/new-module.md` first, then follow the `modules/sample` golden reference to add a "Customer Follow-Up" module (customer name, follow-up channel, notes, next follow-up time, department & owner data scope) along with its Vue management page. Run `.\scripts\verify.ps1` when done and make sure every check passes.
