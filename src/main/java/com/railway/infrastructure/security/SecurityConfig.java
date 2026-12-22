package com.railway.infrastructure.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import java.util.UUID;

/**
 * Security boundary configuration:
 * <ul>
 *     <li>Never hardcodes production credentials; reads secrets from environment variables.</li>
 *     <li>Enforces RBAC across Actuator, Reporting, Admin, and Booking APIs.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(
            PasswordEncoder encoder,
            @Value("${railway.infrastructure.security.admin-username:railway-admin}") String adminUser,
            @Value("${railway.infrastructure.security.admin-password:}") String adminPassword,
            @Value("${railway.infrastructure.security.operator-username:railway-operator}") String operatorUser,
            @Value("${railway.infrastructure.security.operator-password:}") String operatorPassword) {

        String resolvedAdminPwd = (adminPassword == null || adminPassword.isBlank())
                ? generateEphemeralPassword("ADMIN") : adminPassword;
        String resolvedOperatorPwd = (operatorPassword == null || operatorPassword.isBlank())
                ? generateEphemeralPassword("OPERATOR") : operatorPassword;

        UserDetails admin = User.builder()
                .username(adminUser)
                .password(encoder.encode(resolvedAdminPwd))
                .roles("ADMIN", "OPERATOR", "PASSENGER")
                .build();

        UserDetails operator = User.builder()
                .username(operatorUser)
                .password(encoder.encode(resolvedOperatorPwd))
                .roles("OPERATOR", "PASSENGER")
                .build();

        return new InMemoryUserDetailsManager(admin, operator);
    }

    @Bean
    @ConditionalOnWebApplication
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/trains/**").permitAll()
                        .requestMatchers("/api/v1/reports/**").hasAnyRole("ADMIN", "OPERATOR")
                        .requestMatchers("/api/v1/bookings/**").hasAnyRole("ADMIN", "OPERATOR", "PASSENGER")
                        .anyRequest().authenticated()
                )
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }

    private String generateEphemeralPassword(String role) {
        String ephemeral = UUID.randomUUID().toString();
        log.warn("Environment variable password not set for {}; generated ephemeral startup credential (do not log value).", role);
        return ephemeral;
    }
}
