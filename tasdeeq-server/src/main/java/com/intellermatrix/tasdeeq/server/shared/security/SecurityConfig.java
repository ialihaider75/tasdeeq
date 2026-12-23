package com.intellermatrix.tasdeeq.server.shared.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The catch-all chain: everything not claimed by a more specific, module-owned chain (see
 * {@code AdminSecurityConfig} @Order(1), {@code tenant.internal.security.IntegratorSecurityConfig}
 * @Order(2), {@code gateway.internal.security.GatewayDeviceSecurityConfig} @Order(3)). Its
 * {@code @Order}
 * must stay higher (less specific, evaluated last) than any scoped chain — a new module adding
 * its own {@code securityMatcher}-scoped chain must give it an {@code @Order} lower than this
 * one's, or this catch-all claims the request first and the new chain never runs.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    @Order(4)
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        // Everything else (actuator, springdoc, webhooks/gateway endpoints added by later
        // milestones) stays open for now; each of those adds its own auth story when it lands.
        http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll());
        return http.build();
    }
}
