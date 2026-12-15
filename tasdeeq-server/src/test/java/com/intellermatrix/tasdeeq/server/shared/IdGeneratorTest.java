package com.intellermatrix.tasdeeq.server.shared;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class IdGeneratorTest {

    @Test
    void newIdStartsWithTheGivenPrefix() {
        IdGenerator generator = new IdGenerator(Clock.systemUTC());

        assertThat(generator.newId(IdPrefix.VERIFICATION)).startsWith(IdPrefix.VERIFICATION.value());
    }

    @Test
    void newIdIsUniqueAcrossRepeatedCalls() {
        IdGenerator generator = new IdGenerator(Clock.systemUTC());

        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            ids.add(generator.newId(IdPrefix.VERIFICATION));
        }

        assertThat(ids).hasSize(1000);
    }

    @Test
    void newIdIsLexicographicallySortableByCreationTimeOrder() {
        Instant base = Instant.parse("2026-01-01T00:00:00Z");
        TestClock clock = new TestClock(base);
        IdGenerator generator = new IdGenerator(clock);

        String first = generator.newId(IdPrefix.VERIFICATION);
        clock.advance(java.time.Duration.ofSeconds(5));
        String second = generator.newId(IdPrefix.VERIFICATION);

        assertThat(first.compareTo(second)).isLessThan(0);
    }

    /** A mutable test double so successive {@code newId} calls see advancing instants. */
    private static final class TestClock extends Clock {
        private Instant instant;

        TestClock(Instant instant) {
            this.instant = instant;
        }

        void advance(java.time.Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
