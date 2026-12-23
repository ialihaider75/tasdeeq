package com.intellermatrix.tasdeeq.server.gateway.internal.security;

import com.intellermatrix.tasdeeq.server.gateway.DeviceAuthenticator;
import com.intellermatrix.tasdeeq.server.gateway.ResolvedDevice;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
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
class DeviceCredentialAuthFilterTest {

    @Mock
    private DeviceAuthenticator authenticator;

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
    void shouldNotFilterSkipsThePairEndpointSinceItHasNoCredentialYet() {
        when(request.getServletPath()).thenReturn("/gateway/v1/pair");
        DeviceCredentialAuthFilter filter = new DeviceCredentialAuthFilter(authenticator, exceptionResolver);

        assertThat(filter.shouldNotFilter(request)).isTrue();
    }

    @Test
    void shouldNotFilterAppliesToEveryOtherGatewayPath() {
        when(request.getServletPath()).thenReturn("/gateway/v1/heartbeat");
        DeviceCredentialAuthFilter filter = new DeviceCredentialAuthFilter(authenticator, exceptionResolver);

        assertThat(filter.shouldNotFilter(request)).isFalse();
    }

    @Test
    void onSuccessfulAuthenticationSetsTheResolvedDeviceAndContinuesTheChain() throws Exception {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn("Device abc");
        ResolvedDevice resolved = new ResolvedDevice("dev_1", "+923211234567");
        when(authenticator.authenticate("Device abc")).thenReturn(resolved);
        DeviceCredentialAuthFilter filter = new DeviceCredentialAuthFilter(authenticator, exceptionResolver);

        filter.doFilterInternal(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(resolved);
        verify(chain).doFilter(request, response);
        verify(exceptionResolver, never()).resolveException(any(), any(), any(), any());
    }

    @Test
    void onAuthenticationFailureRoutesToTheExceptionResolverAndNeverContinuesTheChain() throws Exception {
        when(request.getHeader(HttpHeaders.AUTHORIZATION)).thenReturn(null);
        TsqApiException unauthorized = new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "no credential");
        when(authenticator.authenticate(null)).thenThrow(unauthorized);
        DeviceCredentialAuthFilter filter = new DeviceCredentialAuthFilter(authenticator, exceptionResolver);

        filter.doFilterInternal(request, response, chain);

        verify(exceptionResolver).resolveException(request, response, null, unauthorized);
        verify(chain, never()).doFilter(any(), any());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
