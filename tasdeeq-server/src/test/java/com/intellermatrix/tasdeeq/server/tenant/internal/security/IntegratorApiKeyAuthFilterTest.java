package com.intellermatrix.tasdeeq.server.tenant.internal.security;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.ClientAppAuthenticator;
import com.intellermatrix.tasdeeq.server.tenant.ResolvedClientApp;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegratorApiKeyAuthFilterTest {

    @Mock
    private ClientAppAuthenticator authenticator;

    @Mock
    private HandlerExceptionResolver exceptionResolver;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private FilterChain chain;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onSuccessfulAuthenticationSetsTheResolvedClientAppAndContinuesTheChain() throws Exception {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn("Bearer tsq_live_abc");
        ResolvedClientApp resolved = new ResolvedClientApp("app_1");
        when(authenticator.authenticate("Bearer tsq_live_abc")).thenReturn(resolved);
        IntegratorApiKeyAuthFilter filter = new IntegratorApiKeyAuthFilter(authenticator, exceptionResolver);

        filter.doFilterInternal(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(resolved);
        verify(chain).doFilter(request, response);
        verify(exceptionResolver, never()).resolveException(any(), any(), any(), any());
    }

    @Test
    void onAuthenticationFailureRoutesToTheExceptionResolverAndNeverContinuesTheChain() throws Exception {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn(null);
        TsqApiException unauthorized = new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "no key");
        when(authenticator.authenticate(null)).thenThrow(unauthorized);
        IntegratorApiKeyAuthFilter filter = new IntegratorApiKeyAuthFilter(authenticator, exceptionResolver);

        filter.doFilterInternal(request, response, chain);

        verify(exceptionResolver).resolveException(request, response, null, unauthorized);
        verify(chain, never()).doFilter(any(), any());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
