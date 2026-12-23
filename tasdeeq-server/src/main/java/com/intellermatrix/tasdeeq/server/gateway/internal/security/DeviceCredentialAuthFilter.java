package com.intellermatrix.tasdeeq.server.gateway.internal.security;

import com.intellermatrix.tasdeeq.server.gateway.DeviceAuthenticator;
import com.intellermatrix.tasdeeq.server.gateway.ResolvedDevice;
import com.intellermatrix.tasdeeq.server.gateway.internal.util.GatewayPaths;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;

/**
 * Resolves the {@code Authorization} header on {@code /gateway/v1/**} (except {@code /pair},
 * which has no credential yet) to a {@link ResolvedDevice} via {@link DeviceAuthenticator}. Lives
 * in {@code gateway}, not {@code shared}, for the same reason {@code IntegratorApiKeyAuthFilter}
 * lives in {@code tenant}: it needs a module-owned collaborator, and {@code shared} depending on
 * it while {@code gateway} depends on {@code shared} would be a module cycle.
 */
@Component
class DeviceCredentialAuthFilter extends OncePerRequestFilter {

    private final DeviceAuthenticator authenticator;
    private final HandlerExceptionResolver exceptionResolver;

    DeviceCredentialAuthFilter(
            DeviceAuthenticator authenticator,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.authenticator = authenticator;
        this.exceptionResolver = exceptionResolver;
    }

    /**
     * {@code /gateway/v1/pair} has no credential yet -- it's how a device first gets one -- so it
     * must never be asked to present {@code Authorization: Device <credential>}.
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return GatewayPaths.PAIR.equals(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            ResolvedDevice resolved = authenticator.authenticate(request.getHeader(HttpHeaders.AUTHORIZATION));
            SecurityContextHolder.getContext()
                    .setAuthentication(new UsernamePasswordAuthenticationToken(resolved, null, List.of()));
            chain.doFilter(request, response);
        } catch (TsqApiException e) {
            exceptionResolver.resolveException(request, response, null, e);
        }
    }
}
