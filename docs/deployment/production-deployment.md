# Production Deployment Guide

## Architecture Distinction
1. **Part 1 Standalone (`com.railway.Main`)**: Interactive CLI only — not a web server and not intended for cloud HTTP hosting.
2. **Integrated Spring Boot Backend (`com.railway.infrastructure.RailwayInfrastructureApplication`)**: Production-ready HTTP/Actuator service + Flyway + PostgreSQL + background outbox worker.

## Recommended Platform Evaluation
- **Backend Hosting**: **Render** (Docker or Java 21 Web Service running `java -jar target/railway-ticket-booking-simulator-1.0.0-SNAPSHOT.jar --spring.profiles.active=postgres`).
- **Managed Database**: **Neon PostgreSQL** or **Render Managed PostgreSQL** (PostgreSQL 16).
- **CI/CD**: **GitHub Actions** (`.github/workflows/ci.yml`) building and verifying every push/PR to `main`.
- **Frontend**: Only needed if a separate web UI (e.g., React/Next.js on Vercel) is added later; configure Spring Security CORS (`CorsConfigurationSource`) for the frontend origin.

## Production Checklist
1. **Provision PostgreSQL 16** and obtain `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`.
2. **Set Environment Variables** on the host platform (never commit `.env`):
   - `SPRING_PROFILES_ACTIVE=postgres`
   - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`
   - `RAILWAY_ADMIN_USER`, `RAILWAY_ADMIN_PASSWORD`
   - `RAILWAY_OPERATOR_USER`, `RAILWAY_OPERATOR_PASSWORD`
   - `SERVER_PORT=8080`
3. **Flyway Migrations**: Enabled by default (`spring.flyway.enabled=true`) with `spring.jpa.hibernate.ddl-auto=validate`, ensuring schema validation on every boot.
4. **Health Checks**: Point platform liveness/readiness probes to `/actuator/health`.
5. **Logs & Restart Safety**: Structured SLF4J/Logback logs include MDC `correlationId`; HikariCP pool, `BoundedAsyncExecutor` (`@PreDestroy`), and `DurableOutboxService` (`FOR UPDATE SKIP LOCKED`) recover cleanly across restarts.
