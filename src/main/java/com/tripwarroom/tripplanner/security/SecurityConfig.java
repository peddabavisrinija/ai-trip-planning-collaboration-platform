package com.tripwarroom.tripplanner.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http,
            JwtAuthenticationWebFilter jwtFilter) {

        return http
                .csrf(csrf -> csrf.disable())

                .authorizeExchange(exchanges -> exchanges

                        .pathMatchers(
                                HttpMethod.POST,
                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout"
                        ).permitAll()

                        // Company administrators manage Concierge knowledge documents.
                        .pathMatchers(
                                HttpMethod.POST,
                                "/api/v1/concierge/knowledge/**"
                        ).hasRole("COMPANY_ADMIN")
                        // Only Company Administrators can list knowledge documents.
                        .pathMatchers(
                                HttpMethod.GET,
                                "/api/v1/concierge/knowledge/**"
                        ).hasRole("COMPANY_ADMIN")

                        // Only Company Administrators can deactivate knowledge documents.
                        .pathMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/concierge/knowledge/**"
                        ).hasRole("COMPANY_ADMIN")

                        // WebSocket handler validates a short-lived,
                        // single-use ticket before accepting a connection.
                        .pathMatchers("/ws/trips/**").permitAll()

                        // Company administrators manage venue records.
                        .pathMatchers(
                                HttpMethod.POST,
                                "/api/v1/venues/**"
                        ).hasRole("COMPANY_ADMIN")

                        .pathMatchers(
                                HttpMethod.PUT,
                                "/api/v1/venues/**"
                        ).hasRole("COMPANY_ADMIN")

                        .pathMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/venues/**"
                        ).hasRole("COMPANY_ADMIN")

                        .pathMatchers(
                                HttpMethod.DELETE,
                                "/api/v1/venues/**"
                        ).hasRole("COMPANY_ADMIN")

                        .anyExchange().authenticated()
                )

                .addFilterAt(
                        jwtFilter,
                        org.springframework.security.config.web.server.SecurityWebFiltersOrder.AUTHENTICATION
                )

                .build();
    }
}