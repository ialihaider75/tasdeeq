package com.intellermatrix.tasdeeq.server.shared.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.HandlerExceptionResolver;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class AdminApiKeyAuthFilterTest {

    @Mock
    private HandlerExceptionResolver exceptionResolver;

    @Test
    void rejectsAMissingAdminKeyAtConstruction() {
        assertThrows(IllegalStateException.class, () -> new AdminApiKeyAuthFilter(null, exceptionResolver));
    }

    @Test
    void rejectsABlankAdminKeyAtConstruction() {
        assertThrows(IllegalStateException.class, () -> new AdminApiKeyAuthFilter("   ", exceptionResolver));
    }
}
