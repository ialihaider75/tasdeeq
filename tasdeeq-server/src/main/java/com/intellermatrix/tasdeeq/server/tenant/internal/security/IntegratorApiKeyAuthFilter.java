package com.intellermatrix.tasdeeq.server.tenant.internal.security;

import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.ClientAppAuthenticator;
import com.intellermatrix.tasdeeq.server.tenant.ResolvedClientApp;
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
 * Resolves the {@code Authorization} header on {@code /v1/**} (the integrator's backend, spec
 * §8.7's "Rules for integrators" — never named "Client*" or "Public*": the former collides with
 * {@code ClientApp} the domain entity, the latter wrongly implies no authentication) to a
 * {@link ResolvedClientApp} via {@link ClientAppAuthenticator}. Lives in {@code tenant}, not
 * {@code shared}: a {@code shared} class depending on {@code tenant.ClientAppAuthenticator} while
 * {@code tenant} itself depends on {@code shared} (for {@code IdGenerator}/{@code TsqApiException})
 * is a module cycle Spring Modulith's {@code ApplicationModules.verify()} rejects. Failures are
 * handed to the normal {@code @RestControllerAdvice} machinery via {@link HandlerExceptionResolver}
 * so they get the same RFC 9457 shape as every other error, not Spring Security's default 401 body
 * (M1-design.md's auth-failure-shape decision).
 */
@Component
class IntegratorApiKeyAuthFilter extends OncePerRequestFilter {

    private final ClientAppAuthenticator authenticator;
    private final HandlerExceptionResolver exceptionResolver;

    public IntegratorApiKeyAuthFilter(
            ClientAppAuthenticator authenticator,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.authenticator = authenticator;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            ResolvedClientApp resolved = authenticator.authenticate(request.getHeader(HttpHeaders.AUTHORIZATION));
            SecurityContextHolder.getContext()
                    .setAuthentication(new UsernamePasswordAuthenticationToken(resolved, null, List.of()));
            chain.doFilter(request, response);
        } catch (TsqApiException e) {
            exceptionResolver.resolveException(request, response, null, e);
        }
    }
}
