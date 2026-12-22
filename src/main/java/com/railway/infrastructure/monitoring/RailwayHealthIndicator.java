package com.railway.infrastructure.monitoring;

import com.railway.infrastructure.persistence.jpa.OutboxEventJpaRepository;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

@Component("railwayInfrastructure")
public class RailwayHealthIndicator implements HealthIndicator {

    private final DataSource dataSource;
    private final OutboxEventJpaRepository outboxJpa;
    private final RailwayMetrics metrics;

    public RailwayHealthIndicator(DataSource dataSource,
                                  OutboxEventJpaRepository outboxJpa,
                                  RailwayMetrics metrics) {
        this.dataSource = dataSource;
        this.outboxJpa = outboxJpa;
        this.metrics = metrics;
    }

    @Override
    public Health health() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1")) {
            boolean ok = rs.next() && rs.getInt(1) == 1;
            if (!ok) {
                return Health.down().withDetail("database", "SELECT 1 returned unexpected result").build();
            }
            String product = conn.getMetaData().getDatabaseProductName();
            int pendingOutbox = outboxJpa.findPendingOrRetryable().size();
            return Health.up()
                    .withDetail("databaseProduct", product)
                    .withDetail("hikariActiveConnections", metrics.getActiveDbConnections())
                    .withDetail("hikariTotalConnections", metrics.getTotalDbConnections())
                    .withDetail("pendingOutboxEvents", pendingOutbox)
                    .build();
        } catch (Exception ex) {
            return Health.down(ex).withDetail("database", "unreachable").build();
        }
    }
}
