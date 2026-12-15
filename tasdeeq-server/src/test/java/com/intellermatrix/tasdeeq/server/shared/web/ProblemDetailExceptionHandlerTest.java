package com.intellermatrix.tasdeeq.server.shared.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ThrowawayController.class)
class ProblemDetailExceptionHandlerTest {

    @org.springframework.beans.factory.annotation.Autowired
    private MockMvc mockMvc;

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
}
