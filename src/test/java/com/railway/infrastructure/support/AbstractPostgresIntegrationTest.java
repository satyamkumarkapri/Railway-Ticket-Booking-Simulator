package com.railway.infrastructure.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Shared real-PostgreSQL test harness:
 * uses Testcontainers PostgreSQL when Docker is available, and automatically falls back
 * to Zonky Embedded PostgreSQL (real PostgreSQL binary) when Docker daemon is unavailable,
 * ensuring all PostgreSQL-specific locking, constraints, and isolation tests execute for real.
 */
public abstract class AbstractPostgresIntegrationTest {

    private static final Object LOCK = new Object();
    private static volatile boolean initialized = false;
    private static volatile String jdbcUrl;
    private static volatile String username;
    private static volatile String password;

    private static PostgreSQLContainer<?> container;
    private static EmbeddedPostgres embeddedPostgres;

    private static void ensureStarted() {
        if (initialized) {
            return;
        }
        synchronized (LOCK) {
            if (initialized) {
                return;
            }
            if (isDockerRunning()) {
                container = new PostgreSQLContainer<>("postgres:16-alpine")
                        .withDatabaseName("railway_test")
                        .withUsername("railway_test")
                        .withPassword("railway_test_pwd");
                container.start();
                jdbcUrl = container.getJdbcUrl();
                username = container.getUsername();
                password = container.getPassword();
            } else {
                try {
                    embeddedPostgres = EmbeddedPostgres.builder().start();
                    jdbcUrl = embeddedPostgres.getJdbcUrl("postgres", "postgres");
                    username = "postgres";
                    password = "postgres";
                } catch (IOException ex) {
                    throw new UncheckedIOException("Failed starting EmbeddedPostgres", ex);
                }
            }
            initialized = true;
        }
    }

    private static boolean isDockerRunning() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }

    @DynamicPropertySource
    static void registerPostgresProperties(DynamicPropertyRegistry registry) {
        ensureStarted();
        registry.add("spring.datasource.url", () -> jdbcUrl);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("railway.infrastructure.outbox.poll-interval-ms", () -> "60000");
    }
}
