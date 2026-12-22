# Environment Configuration

All sensitive credentials are externalized via environment variables. Copy `.env.example` to `.env` for local runs (`.env` is excluded by `.gitignore`).

| Variable | Default (`application*.yml`) | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `postgres` | Active Spring profile (`postgres` or `h2`) |
| `DB_HOST` | `localhost` | PostgreSQL hostname |
| `DB_PORT` | `5432` | PostgreSQL port |
| `DB_NAME` | `railway_booking` | Database name |
| `DB_USER` | `railway_app` | Database username |
| `DB_PASSWORD` | *(empty — required for `postgres`)* | Database password |
| `POSTGRES_PASSWORD` | *(required by `docker-compose.yml`)* | Superuser password for Docker Postgres |
| `DB_POOL_MAX` | `20` | HikariCP maximum pool size |
| `DB_POOL_MIN_IDLE` | `5` | HikariCP minimum idle connections |
| `SERVER_PORT` | `8080` | Embedded Tomcat HTTP port |
| `RAILWAY_ADMIN_USER` | `railway-admin` | Admin basic-auth username |
| `RAILWAY_ADMIN_PASSWORD` | *(ephemeral if unset)* | Admin basic-auth password |
| `RAILWAY_OPERATOR_USER` | `railway-operator` | Operator basic-auth username |
| `RAILWAY_OPERATOR_PASSWORD` | *(ephemeral if unset)* | Operator basic-auth password |
