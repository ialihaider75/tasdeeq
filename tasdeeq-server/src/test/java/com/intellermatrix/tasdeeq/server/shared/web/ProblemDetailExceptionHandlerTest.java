package com.intellermatrix.tasdeeq.server.shared.web;

import com.intellermatrix.tasdeeq.server.gateway.DeviceAuthenticator;
import com.intellermatrix.tasdeeq.server.tenant.ClientAppAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code @WebMvcTest} auto-includes any bean implementing {@code jakarta.servlet.Filter}
 * (that's how {@code AdminApiKeyAuthFilter}/{@code IntegratorApiKeyAuthFilter} get picked up), and
 * {@code @AutoConfigureMockMvc} applies every such bean to requests by default — but the
 * {@code @Configuration} classes that actually build their real {@code SecurityFilterChain}s
 * aren't in scope in this slice, so Spring Boot's own default deny-all/HTTP-Basic security takes
 * over instead of our permitAll chains. This test is about the exception handler, not security,
 * so filter application is disabled; {@link ClientAppAuthenticator} is still mocked because the
 * filter bean itself is still constructed (just never invoked) and needs it to assemble.
 * {@code tasdeeq.admin.key} is likewise given a dummy value: {@code AdminApiKeyAuthFilter} fails
 * fast on a blank key, and this slice has no active profile to pick one up from
 * {@code application-test.yml}. {@link DeviceAuthenticator} is mocked for the same reason as
 * {@link ClientAppAuthenticator} -- {@code DeviceCredentialAuthFilter} (M2-T1) is a {@code Filter}
 * bean too, and its own real implementation needs the JPA {@code GatewayDeviceRepository}, which
 * this slice doesn't load. Never add {@code @ActiveProfiles("test")} to this class:
 * {@link ThrowawayController} is {@code @Profile("!test")}, so activating "test" here would make
 * it disappear from this slice's own context too.
 */
@WebMvcTest(controllers = ThrowawayController.class)
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "tasdeeq.admin.key=test-admin-key")
class ProblemDetailExceptionHandlerTest {

    @org.springframework.beans.factory.annotation.Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClientAppAuthenticator clientAppAuthenticator;

    @MockitoBean
    private DeviceAuthenticator deviceAuthenticator;

    @Test
    void mapsTsqApiExceptionToAProblemDetailWithTheStableCode() throws Exception {
        mockMvc.perform(get("/throwaway/invalid-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_number"));
    }

    @Test
    void mapsRateLimitedExceptionToA429WithRetryAfterHeader() throws Exception {
        mockMvc.perform(get("/throwaway/rate-limited"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"))
                .andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void mapsAValidationFailureToA400WithTheStableCode() throws Exception {
        mockMvc.perform(post("/throwaway/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void mapsAnUnexpectedExceptionToA500WithTheStableCodeAndNoLeakedDetail() throws Exception {
        mockMvc.perform(get("/throwaway/unexpected-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("internal_error"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("boom"))));
    }
}
