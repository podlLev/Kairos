package com.kairos.availability;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimeIntervalTest {

    private static final Instant T0 = Instant.parse("2030-01-14T10:00:00Z");

    @Test
    void rejectsEmptyOrReversedIntervals() {
        assertThatThrownBy(() -> new TimeInterval(T0, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeInterval(T0, T0.minusSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TimeInterval(null, T0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reportsDuration() {
        assertThat(interval(0, 90).duration()).isEqualTo(Duration.ofMinutes(90));
    }

    @Test
    void touchingIntervalsDoNotOverlap() {
        assertThat(interval(0, 60).overlaps(interval(60, 120))).isFalse();
        assertThat(interval(0, 60).overlaps(interval(59, 120))).isTrue();
        assertThat(interval(0, 120).overlaps(interval(30, 60))).isTrue();
    }

    @Test
    void intersectionIsTheSharedPart() {
        assertThat(interval(0, 60).intersection(interval(30, 90))).contains(interval(30, 60));
        assertThat(interval(0, 120).intersection(interval(30, 60))).contains(interval(30, 60));
    }

    @Test
    void intersectionOfDisjointOrTouchingIntervalsIsEmpty() {
        assertThat(interval(0, 60).intersection(interval(60, 90))).isEmpty();
        assertThat(interval(0, 60).intersection(interval(90, 120))).isEmpty();
    }

    private static TimeInterval interval(int fromMinute, int toMinute) {
        return new TimeInterval(T0.plus(Duration.ofMinutes(fromMinute)), T0.plus(Duration.ofMinutes(toMinute)));
    }
}
