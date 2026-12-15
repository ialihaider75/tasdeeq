package com.intellermatrix.tasdeeq.server.shared.security;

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
 * The {@code /admin/v1/**} filter chain. Lives in {@code shared}, not alongside the module(s) it
 * guards, because {@link AdminApiKeyAuthFilter} depends on nothing module-specific — every
 * module's admin endpoints reuse this by living under {@code /admin/v1/**}, no further wiring
 * needed. Compare {@code IntegratorSecurityConfig} in {@code tenant}, which can't live here
 * because its filter needs a module-owned collaborator (see that class's Javadoc).
 */
@Configuration
@EnableWebSecurity
public class AdminSecurityConfig {

    /**
     * {@link AdminApiKeyAuthFilter} is a {@code @Component} so the chain below can inject it, but
     * that also makes Spring Boot auto-register it as a servlet-container-wide filter applied to
     * every path — not just {@code /admin/v1/**} — on top of the chain's own
     * {@code addFilterBefore}. Disabling that auto-registration here leaves only the one, scoped
     * registration the chain itself adds.
     */
    @Bean
    FilterRegistrationBean<AdminApiKeyAuthFilter> adminApiKeyAuthFilterRegistration(AdminApiKeyAuthFilter filter) {
        FilterRegistrationBean<AdminApiKeyAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurityFilterChain(HttpSecurity http, AdminApiKeyAuthFilter filter) throws Exception {
        http.securityMatcher("/admin/v1/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
