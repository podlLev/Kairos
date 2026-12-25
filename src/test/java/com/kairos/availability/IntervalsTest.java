package com.kairos.availability;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IntervalsTest {

    private static final Instant T0 = Instant.parse("2030-01-14T00:00:00Z");

    @Test
    void mergeSortsAndJoinsOverlappingAndTouchingIntervals() {
        List<TimeInterval> merged = Intervals.merge(List.of(
                iv(120, 180), iv(0, 60), iv(50, 90), iv(90, 100), iv(130, 140)));

        assertThat(merged).containsExactly(iv(0, 100), iv(120, 180));
    }

    @Test
    void mergeOfNothingIsNothing() {
        assertThat(Intervals.merge(List.of())).isEmpty();
    }

    @Test
    void subtractRemovingTheMiddleSplitsTheInterval() {
        assertThat(Intervals.subtract(List.of(iv(0, 100)), List.of(iv(30, 50))))
                .containsExactly(iv(0, 30), iv(50, 100));
    }

    @Test
    void subtractAtTheEdgesShrinksTheInterval() {
        assertThat(Intervals.subtract(List.of(iv(0, 100)), List.of(iv(-10, 20), iv(80, 120))))
                .containsExactly(iv(20, 80));
    }

    @Test
    void subtractCoveringEverythingLeavesNothing() {
        assertThat(Intervals.subtract(List.of(iv(10, 20)), List.of(iv(0, 100)))).isEmpty();
    }

    @Test
    void subtractNonOverlappingLeavesTheBaseUntouched() {
        assertThat(Intervals.subtract(List.of(iv(0, 10)), List.of(iv(20, 30)))).containsExactly(iv(0, 10));
    }

    @Test
    void subtractHandlesManyCutsAcrossManyIntervals() {
        List<TimeInterval> result = Intervals.subtract(
                List.of(iv(0, 60), iv(100, 200)),
                List.of(iv(10, 20), iv(15, 25), iv(55, 110), iv(150, 160)));

        assertThat(result).containsExactly(iv(0, 10), iv(25, 55), iv(110, 150), iv(160, 200));
    }

    @Test
    void subtractIgnoresCutsThatEndBeforeTheInterval() {
        assertThat(Intervals.subtract(List.of(iv(100, 200)), List.of(iv(0, 50), iv(60, 100))))
                .containsExactly(iv(100, 200));
    }

    @Test
    void intersectKeepsOnlySharedParts() {
        assertThat(Intervals.intersect(List.of(iv(0, 60), iv(100, 200)), List.of(iv(30, 120), iv(150, 300))))
                .containsExactly(iv(30, 60), iv(100, 120), iv(150, 200));
    }

    @Test
    void intersectOfDisjointCollectionsIsEmpty() {
        assertThat(Intervals.intersect(List.of(iv(0, 10)), List.of(iv(10, 20)))).isEmpty();
    }

    @Test
    void intersectAllNarrowsDownAcrossCollections() {
        List<TimeInterval> result = Intervals.intersectAll(List.of(
                List.of(iv(0, 100)),
                List.of(iv(20, 120)),
                List.of(iv(0, 50), iv(70, 90))));

        assertThat(result).containsExactly(iv(20, 50), iv(70, 90));
    }

    @Test
    void intersectAllOfNothingIsNothing() {
        assertThat(Intervals.intersectAll(List.of())).isEmpty();
    }

    @Test
    void atLeastDropsShortIntervals() {
        assertThat(Intervals.atLeast(List.of(iv(0, 20), iv(30, 90), iv(100, 160)), Duration.ofMinutes(60)))
                .containsExactly(iv(30, 90), iv(100, 160));
    }

    private static TimeInterval iv(int fromMinute, int toMinute) {
        return new TimeInterval(T0.plus(Duration.ofMinutes(fromMinute)), T0.plus(Duration.ofMinutes(toMinute)));
    }
}
