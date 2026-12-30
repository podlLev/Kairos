package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.kairos.scheduling.TestScheduling.slot;
import static org.assertj.core.api.Assertions.assertThat;

class CandidateGeneratorTest {

    private final CandidateGenerator generator = new CandidateGenerator(TestScheduling.properties());

    @Test
    void generatesEveryGridStartAtWhichTheMeetingFits() {
        List<TimeInterval> result = generator.generate(List.of(slot("09:00", "10:30")), Duration.ofMinutes(60));

        assertThat(result).containsExactly(slot("09:00", "10:00"), slot("09:15", "10:15"), slot("09:30", "10:30"));
    }

    @Test
    void alignsTheFirstStartToTheGrid() {
        List<TimeInterval> result = generator.generate(List.of(slot("09:07", "11:00")), Duration.ofMinutes(60));

        assertThat(result).extracting(TimeInterval::start).first().isEqualTo(Instant.parse("2030-01-14T09:15:00Z"));
        assertThat(result).last().isEqualTo(slot("10:00", "11:00"));
    }

    @Test
    void skipsIntervalsShorterThanTheMeeting() {
        assertThat(generator.generate(List.of(slot("09:00", "09:30")), Duration.ofMinutes(60))).isEmpty();
    }

    @Test
    void worksAcrossSeveralIntervals() {
        List<TimeInterval> result = generator.generate(
                List.of(slot("09:00", "10:00"), slot("14:00", "15:00")), Duration.ofMinutes(60));

        assertThat(result).containsExactly(slot("09:00", "10:00"), slot("14:00", "15:00"));
    }

    @Test
    void alignUpKeepsExactGridPointsAndRoundsOthersUp() {
        assertThat(CandidateGenerator.alignUp(Instant.parse("2030-01-14T09:00:00Z"), 900))
                .isEqualTo(Instant.parse("2030-01-14T09:00:00Z"));
        assertThat(CandidateGenerator.alignUp(Instant.parse("2030-01-14T09:00:00.5Z"), 900))
                .isEqualTo(Instant.parse("2030-01-14T09:15:00Z"));
        assertThat(CandidateGenerator.alignUp(Instant.parse("2030-01-14T09:14:59Z"), 900))
                .isEqualTo(Instant.parse("2030-01-14T09:15:00Z"));
    }
}
