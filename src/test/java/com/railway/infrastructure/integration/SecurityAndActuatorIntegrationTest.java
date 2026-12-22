package com.railway.infrastructure.integration;

import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAndActuatorIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicHealthAndTrainsAreAccessibleAndCorrelationHeadersReturned() throws Exception {
        mockMvc.perform(get("/actuator/health").header("X-Correlation-Id", "CORR-TEST-123"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "CORR-TEST-123"))
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/trains"))
                .andExpect(status().isOk());
    }

    @Test
    void sensitiveEndpointsRequireAuthenticationAndProperRoles() throws Exception {
        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/metrics/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void operatorCanAccessBookingsAndReportsButNotAdminMetrics() throws Exception {
        mockMvc.perform(get("/api/v1/bookings"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/metrics/summary"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanAccessMetricsSummaryAndActuatorMetrics() throws Exception {
        mockMvc.perform(get("/api/v1/metrics/summary"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk());
    }
}
