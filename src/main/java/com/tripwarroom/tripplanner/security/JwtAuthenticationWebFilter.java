
package com.tripwarroom.tripplanner.security;

import com.tripwarroom.tripplanner.entity.User;
import com.tripwarroom.tripplanner.repository.UserRepository;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Component
public class JwtAuthenticationWebFilter implements WebFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthenticationWebFilter(
            JwtService jwtService,
            UserRepository userRepository) {

        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    public Mono<Void> filter(
            ServerWebExchange exchange,
            WebFilterChain chain) {

        // 1. Read the Authorization header.
        String authorizationHeader = exchange.getRequest()
                .getHeaders()
                .getFirst(HttpHeaders.AUTHORIZATION);

        // 2. Continue without authentication if no Bearer token exists.
        if (authorizationHeader == null
                || !authorizationHeader.startsWith("Bearer ")) {

            return chain.filter(exchange);
        }

        String token = authorizationHeader.substring(7).trim();

        if (token.isEmpty()) {
            return chain.filter(exchange);
        }

        // 3. Validate the token and extract the user's email.
        String email;

        try {
            if (!jwtService.isTokenValid(token)) {
                return chain.filter(exchange);
            }

            email = jwtService.extractEmail(token);

            if (email == null || email.isBlank()) {
                return chain.filter(exchange);
            }

        } catch (RuntimeException exception) {
            // Invalid or malformed tokens remain unauthenticated.
            return chain.filter(exchange);
        }

        // 4. Retrieve the current user from PostgreSQL.
        // JPA is blocking, so execute it on boundedElastic.
        return Mono.fromCallable(() ->
                        userRepository.findByEmail(email).orElse(null)
                )
                .subscribeOn(Schedulers.boundedElastic())

                .flatMap(user -> {

                    // 5. Do not authenticate deleted or invalid users.
                    if (user == null || user.getSystemRole() == null) {
                        return chain.filter(exchange);
                    }

                    // 6. Build the authority from the current database role.
                    String authority =
                            "ROLE_" + user.getSystemRole().name();

                    UsernamePasswordAuthenticationToken authentication =
                            UsernamePasswordAuthenticationToken.authenticated(
                                    email,
                                    null,
                                    List.of(
                                            new SimpleGrantedAuthority(authority)
                                    )
                            );

                    // 7. Set authentication in the reactive security context.
                    return chain.filter(exchange)
                            .contextWrite(
                                    ReactiveSecurityContextHolder
                                            .withAuthentication(authentication)
                            );
                });
    }
}
