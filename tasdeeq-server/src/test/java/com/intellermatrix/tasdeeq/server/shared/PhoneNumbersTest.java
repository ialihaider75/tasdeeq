package com.intellermatrix.tasdeeq.server.shared;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhoneNumbersTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "03001234567",
            "3001234567",
            "923001234567",
            "+923001234567",
            "00923001234567",
            "0300 123 4567",
            "0300-123-4567",
            "+92 300 123 4567",
            "+92-300-123-4567"
    })
    void FR5_normalizesKnownPakistaniMobileFormatsToE164(String raw) {
        assertThat(PhoneNumbers.normalize(raw)).isEqualTo("+923001234567");
    }

    @Test
    void FR5_rejectsPakistaniLandlineNumbers() {
        // 021 111 222 333 is a Karachi landline range, not MOBILE.
        assertThatThrownBy(() -> PhoneNumbers.normalize("0211112223"))
                .isInstanceOf(InvalidPhoneNumberException.class);
    }

    @Test
    void FR5_rejectsGarbageInput() {
        assertThatThrownBy(() -> PhoneNumbers.normalize("abc"))
                .isInstanceOf(InvalidPhoneNumberException.class);
    }

    @Test
    void masksAllButTheLeadingPrefixAndTrailingDigits() {
        assertThat(PhoneNumbers.mask("+923001234567")).isEqualTo("+92300****567");
    }
}
