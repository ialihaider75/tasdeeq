package com.intellermatrix.tasdeeq.server.tenant.internal.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * The {@code /v1/**} filter chain — the integrator's backend, spec §8.7's "Rules for integrators"
 * (named "Integrator*", not "Client*"/"Public*": the former collides with {@code ClientApp} the
 * domain entity, the latter wrongly implies no authentication). Lives here, not in {@code shared},
 * because it needs {@link IntegratorApiKeyAuthFilter} (which only {@code tenant} can provide
 * without creating a module cycle — see that class's Javadoc).
 */
@Configuration
@EnableWebSecurity
class IntegratorSecurityConfig {

    /** See {@code AdminSecurityConfig.adminApiKeyAuthFilterRegistration} for why this is needed. */
    @Bean
    FilterRegistrationBean<IntegratorApiKeyAuthFilter> integratorApiKeyAuthFilterRegistration(
            IntegratorApiKeyAuthFilter filter) {
        FilterRegistrationBean<IntegratorApiKeyAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Order(2)
    SecurityFilterChain integratorSecurityFilterChain(HttpSecurity http, IntegratorApiKeyAuthFilter filter)
            throws Exception {
        http.securityMatcher("/v1/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
