package com.billbuddy.backend.config;

import com.billbuddy.backend.features.auth.security.KeycloakJwtAuthenticationConverter;
import com.billbuddy.backend.features.auth.service.UserProvisioningService;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The API is an OAuth 2.0 resource server: Keycloak authenticates users and issues tokens, this
 * app only validates them. Signing keys, issuer and audience come from
 * {@code spring.security.oauth2.resourceserver.jwt.*}.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UserProvisioningService userProvisioningService) throws Exception {
        http
                // No cookies: the token travels in the Authorization header, so CSRF does not apply.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // let the original status of a failed request through, instead of a 401
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/swagger-resources/**",
                                "/webjars/**",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness"
                        ).permitAll()
                        // Role based access: needs the "admin" realm role from Keycloak.
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // Group membership and ownership are checked in the service layer.
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(
                                new KeycloakJwtAuthenticationConverter(userProvisioningService))));

        return http.build();
    }
}
