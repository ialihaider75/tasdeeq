package com.intellermatrix.tasdeeq.server.gateway.internal.security;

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
 * The {@code /gateway/v1/**} filter chain. Lives in {@code gateway}, not {@code shared}, because
 * {@link DeviceCredentialAuthFilter} needs {@code gateway}'s own {@code DeviceAuthenticator} --
 * same reasoning as {@code tenant.internal.security.IntegratorSecurityConfig}. {@code @Order(3)}:
 * a new scoped chain must stay numerically lower than {@code shared.security.SecurityConfig}'s
 * catch-all, which this task bumps from {@code @Order(3)} to {@code @Order(4)} to make room.
 */
@Configuration
@EnableWebSecurity
class GatewayDeviceSecurityConfig {

    /** See {@code AdminSecurityConfig.adminApiKeyAuthFilterRegistration} for why this is needed. */
    @Bean
    FilterRegistrationBean<DeviceCredentialAuthFilter> deviceCredentialAuthFilterRegistration(
            DeviceCredentialAuthFilter filter) {
        FilterRegistrationBean<DeviceCredentialAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Order(3)
    SecurityFilterChain gatewayDeviceSecurityFilterChain(HttpSecurity http, DeviceCredentialAuthFilter filter)
            throws Exception {
        http.securityMatcher("/gateway/v1/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
