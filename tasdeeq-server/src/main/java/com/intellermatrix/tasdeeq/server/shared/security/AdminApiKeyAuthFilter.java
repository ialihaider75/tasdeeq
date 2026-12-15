package com.intellermatrix.tasdeeq.server.shared.security;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Compares the {@code Authorization} header on {@code /admin/v1/**} to the static
 * {@code TSQ_ADMIN_KEY}. Every module's admin endpoints reuse this by living under
 * {@code /admin/v1/**} — no further wiring needed (M1-plan.md's Interfaces note for this task).
 * Uses {@link MessageDigest#isEqual} rather than {@code String.equals} for the comparison: this
 * is the one place a raw secret (not a hash, unlike the tenant client-key path) is compared
 * directly, so a non-constant-time comparison would leak timing information about how many
 * leading characters of a guess are correct.
 */
@Component
public class AdminApiKeyAuthFilter extends OncePerRequestFilter {

    private final String expectedBearer;
    private final HandlerExceptionResolver exceptionResolver;

    public AdminApiKeyAuthFilter(
            @Value("${tasdeeq.admin.key}") String adminKey,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        if (adminKey == null || adminKey.isBlank()) {
            // Without this, a missing TSQ_ADMIN_KEY defaults to "", making expectedBearer
            // "Bearer " — satisfied by anyone sending that literal empty-key header.
            throw new IllegalStateException(
                    "tasdeeq.admin.key (TSQ_ADMIN_KEY) must be set before the server starts");
        }
        this.expectedBearer = String.format("Bearer %s", adminKey);
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {
        try {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header == null || !MessageDigest.isEqual(
                    header.getBytes(StandardCharsets.UTF_8), expectedBearer.getBytes(StandardCharsets.UTF_8))) {
                throw new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Invalid admin key");
            }
            SecurityContextHolder.getContext()
                    .setAuthentication(new UsernamePasswordAuthenticationToken("admin", null, List.of()));
            chain.doFilter(request, response);
        } catch (TsqApiException e) {
            exceptionResolver.resolveException(request, response, null, e);
        }
    }
}
