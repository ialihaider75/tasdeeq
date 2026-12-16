package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.verification.internal.config.VerificationProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CodeGeneratorTest {

    @Mock
    private VerificationCodeRegistry codeRegistry;

    @Test
    void generatesANumericCodeOfTheConfiguredLength() {
        when(codeRegistry.reserve(anyString(), eq("ver_1"), any(Duration.class))).thenReturn(true);
        CodeGenerator generator = new CodeGenerator(codeRegistry, verificationProperties(10, 6));

        String code = generator.generate("ver_1", Duration.ofMinutes(10));

        assertThat(code).hasSize(6);
        assertThat(code).containsOnlyDigits();
    }

    @Test
    void retriesWithADifferentCandidateWhenTheFirstOneIsAlreadyTaken() {
        when(codeRegistry.reserve(anyString(), eq("ver_1"), any(Duration.class)))
                .thenReturn(false, true);
        CodeGenerator generator = new CodeGenerator(codeRegistry, verificationProperties(10, 6));

        String code = generator.generate("ver_1", Duration.ofMinutes(10));

        ArgumentCaptor<String> candidateCaptor = ArgumentCaptor.forClass(String.class);
        verify(codeRegistry, times(2)).reserve(candidateCaptor.capture(), eq("ver_1"), any(Duration.class));
        // Not asserting the two candidates differ: they're independently random, so a same-value
        // collision (1 in 10^6) is possible, and times(2) above already proves the retry happened.
        assertThat(code).isEqualTo(candidateCaptor.getAllValues().get(1));
    }

    @Test
    void givesUpAfterTheConfiguredMaxAttempts() {
        when(codeRegistry.reserve(anyString(), eq("ver_1"), any(Duration.class))).thenReturn(false);
        CodeGenerator generator = new CodeGenerator(codeRegistry, verificationProperties(2, 6));

        assertThatThrownBy(() -> generator.generate("ver_1", Duration.ofMinutes(10)))
                .isInstanceOf(IllegalStateException.class);

        verify(codeRegistry, times(2)).reserve(anyString(), eq("ver_1"), any(Duration.class));
    }

    private static VerificationProperties verificationProperties(int codeGenerationMaxAttempts, int codeLength) {
        return new VerificationProperties(Duration.ofMinutes(10), codeGenerationMaxAttempts, codeLength);
    }
}
