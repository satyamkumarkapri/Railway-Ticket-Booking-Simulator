# Local Deployment Guide

## Prerequisites
- **Java 21 (Temurin / Oracle JDK 21+)**
- **Apache Maven 3.9+**
- **Git**
- **Docker & Docker Compose** (optional — needed only for external PostgreSQL; H2 PostgreSQL-mode runs with zero external setup)

## 1. Standalone Part 1 Console (In-Memory)
```bash
mvn clean compile
mvn exec:java
```
Runs `com.railway.Main` with `SampleDataLoader` in-memory repositories.

## 2. Integrated Application (H2 PostgreSQL-Compatibility Mode)
```bash
mvn exec:java -Punified -Dspring.profiles.active=h2
# Or Spring Boot Web / Actuator server:
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

## 3. Integrated Application with Local PostgreSQL (Docker Compose)
```bash
cp .env.example .env
# Edit .env to set DB_PASSWORD and POSTGRES_PASSWORD
docker compose up -d postgres
docker compose ps

# Start unified 19-option console
mvn exec:java -Punified -Dspring.profiles.active=postgres

# Or start Spring Boot Web / Actuator server
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```
Flyway automatically runs `db/migration/V1__initial_schema.sql` and `V2__seed_sample_data.sql` on startup.

## 4. Verification
- Health endpoint (when running web mode): `curl http://localhost:8080/actuator/health`
- Automated suite: `mvn clean verify`
