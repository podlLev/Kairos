package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;
import com.kairos.scheduling.RuleScore;
import com.kairos.scheduling.SchedulingPreferences;
import com.kairos.scheduling.SchedulingProperties;
import com.kairos.scheduling.ScoringContext;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

import static com.kairos.scheduling.TestScheduling.context;
import static com.kairos.scheduling.TestScheduling.interval;
import static com.kairos.scheduling.TestScheduling.properties;
import static com.kairos.scheduling.TestScheduling.slot;
import static com.kairos.scheduling.TestScheduling.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Behaviour of the five scoring rules. Monday 2030-01-14, UTC unless stated otherwise. */
class RulesTest {

    private static final double EPS = 1e-9;
    private final SchedulingProperties props = properties();

    private final UserAvailability workday = user("UTC", slot("09:00", "18:00"));

    // ---- comfort: share of the meeting inside the core hours 10:00-16:00

    @Test
    void comfortIsFullInsideTheCoreHours() {
        RuleScore score = new ComfortRule(props).score(slot("11:00", "12:00"), context(none(), workday)).orElseThrow();

        assertThat(score.value()).isEqualTo(1.0);
        assertThat(score.reason().key()).isEqualTo("scheduling.reason.comfort.good");
    }

    @Test
    void comfortIsZeroOutsideTheCoreHours() {
        RuleScore score = new ComfortRule(props).score(slot("08:00", "09:00"), context(none(), workday)).orElseThrow();

        assertThat(score.value()).isEqualTo(0.0);
        assertThat(score.reason().key()).isEqualTo("scheduling.reason.comfort.bad");
    }

    @Test
    void comfortIsProportionalWhenTheMeetingStraddlesTheEdge() {
        RuleScore score = new ComfortRule(props).score(slot("15:30", "16:30"), context(none(), workday)).orElseThrow();

        assertThat(score.value()).isCloseTo(0.5, within(EPS));
    }

    @Test
    void comfortAveragesParticipantsFromDifferentTimeZones() {
        // 08:00-09:00 UTC is 10:00-11:00 in Kyiv (UTC+2, comfortable) but 08:00-09:00 in London (not).
        ScoringContext ctx = context(none(), user("Europe/Kyiv", slot("07:00", "16:00")), workday);

        RuleScore score = new ComfortRule(props).score(slot("08:00", "09:00"), ctx).orElseThrow();

        assertThat(score.value()).isCloseTo(0.5, within(EPS));
    }

    // ---- lunch: 1 - share of the meeting inside 12:00-13:00

    @Test
    void lunchRuleRewardsSlotsAwayFromLunch() {
        RuleScore score = new LunchRule(props).score(slot("14:00", "15:00"), context(none(), workday)).orElseThrow();

        assertThat(score.value()).isEqualTo(1.0);
        assertThat(score.reason()).isNull();
    }

    @Test
    void lunchRulePenalisesOverlap() {
        LunchRule rule = new LunchRule(props);

        assertThat(rule.score(slot("12:00", "13:00"), context(none(), workday)).orElseThrow().value()).isEqualTo(0.0);
        RuleScore half = rule.score(slot("11:30", "12:30"), context(none(), workday)).orElseThrow();
        assertThat(half.value()).isCloseTo(0.5, within(EPS));
        assertThat(half.reason().key()).isEqualTo("scheduling.reason.lunch.bad");
    }

    // ---- fragmentation: awkward gaps shorter than 45 minutes next to the slot

    @Test
    void noAwkwardGapScoresOne() {
        FragmentationRule rule = new FragmentationRule(props);

        assertThat(rule.score(slot("09:00", "10:00"), context(none(), workday)).orElseThrow().value()).isEqualTo(1.0);
        assertThat(rule.score(slot("17:00", "18:00"), context(none(), workday)).orElseThrow().value()).isEqualTo(1.0);
        RuleScore middle = rule.score(slot("12:00", "13:00"), context(none(), workday)).orElseThrow();
        assertThat(middle.value()).isEqualTo(1.0);
        assertThat(middle.reason().key()).isEqualTo("scheduling.reason.fragmentation.good");
    }

    @Test
    void oneAwkwardGapScoresHalfAndTwoScoreZero() {
        FragmentationRule rule = new FragmentationRule(props);

        RuleScore oneGap = rule.score(slot("09:15", "10:15"), context(none(), workday)).orElseThrow();
        assertThat(oneGap.value()).isCloseTo(0.5, within(EPS));
        assertThat(oneGap.reason().key()).isEqualTo("scheduling.reason.fragmentation.bad");
        assertThat(oneGap.reason().args()).containsExactly(45L);

        UserAvailability narrow = user("UTC", slot("09:00", "11:00"));
        assertThat(rule.score(slot("09:30", "10:30"), context(none(), narrow)).orElseThrow().value())
                .isCloseTo(0.0, within(EPS));
    }

    @Test
    void aGapOfExactlyTheMinimumIsNotAwkward() {
        RuleScore score = new FragmentationRule(props)
                .score(slot("09:45", "10:45"), context(none(), workday)).orElseThrow();

        assertThat(score.value()).isEqualTo(1.0);
    }

    @Test
    void fragmentationLooksAtTheFreeIntervalContainingTheSlot() {
        UserAvailability split = user("UTC", slot("09:00", "10:00"), slot("14:00", "18:00"));

        RuleScore score = new FragmentationRule(props)
                .score(slot("14:00", "15:00"), context(none(), split)).orElseThrow();

        assertThat(score.value()).isEqualTo(1.0);
    }

    // ---- preferred time: only with a stated preference

    @Test
    void preferredTimeDoesNotApplyWithoutPreferences() {
        assertThat(new PreferredTimeRule(props).score(slot("11:00", "12:00"), context(none(), workday))).isEmpty();
        assertThat(new PreferredTimeRule(props).score(slot("11:00", "12:00"), context(null, workday))).isEmpty();
    }

    @Test
    void preferredTimeRangeIsMeasuredAsShareOfTheMeeting() {
        SchedulingPreferences afternoon = new SchedulingPreferences(Set.of(), LocalTime.of(13, 0), LocalTime.of(18, 0));
        PreferredTimeRule rule = new PreferredTimeRule(props);

        RuleScore inside = rule.score(slot("14:00", "15:00"), context(afternoon, workday)).orElseThrow();
        assertThat(inside.value()).isEqualTo(1.0);
        assertThat(inside.reason().key()).isEqualTo("scheduling.reason.preferred.good");

        RuleScore outside = rule.score(slot("11:00", "12:00"), context(afternoon, workday)).orElseThrow();
        assertThat(outside.value()).isEqualTo(0.0);
        assertThat(outside.reason().key()).isEqualTo("scheduling.reason.preferred.bad");

        assertThat(rule.score(slot("12:30", "13:30"), context(afternoon, workday)).orElseThrow().value())
                .isCloseTo(0.5, within(EPS));
    }

    @Test
    void preferredDaysAndTimeAreAveraged() {
        SchedulingPreferences tuesdayAfternoon = new SchedulingPreferences(
                Set.of(DayOfWeek.TUESDAY), LocalTime.of(13, 0), LocalTime.of(18, 0));
        PreferredTimeRule rule = new PreferredTimeRule(props);

        // Monday afternoon: time matches (1.0) but the day does not (0.0)
        assertThat(rule.score(slot("14:00", "15:00"), context(tuesdayAfternoon, workday)).orElseThrow().value())
                .isCloseTo(0.5, within(EPS));
        // Tuesday afternoon: both match
        TimeInterval tuesday = interval("2030-01-15T14:00:00Z", "2030-01-15T15:00:00Z");
        assertThat(rule.score(tuesday, context(tuesdayAfternoon, workday)).orElseThrow().value()).isEqualTo(1.0);
    }

    @Test
    void preferencesAreInterpretedInTheOrganizersZone() {
        // 11:00-12:00 UTC is 13:00-14:00 in Kyiv, which is inside the organizer's afternoon.
        SchedulingPreferences afternoon = new SchedulingPreferences(Set.of(), LocalTime.of(13, 0), LocalTime.of(18, 0));
        ScoringContext kyivOrganizer = new ScoringContext(
                context(afternoon, workday).participants(), interval("2030-01-14T00:00:00Z", "2030-01-21T00:00:00Z"),
                java.time.ZoneId.of("Europe/Kyiv"), afternoon);

        assertThat(new PreferredTimeRule(props).score(slot("11:00", "12:00"), kyivOrganizer).orElseThrow().value())
                .isEqualTo(1.0);
    }

    // ---- sooner: linear from the start to the end of the window

    @Test
    void soonerFallsLinearlyAcrossTheWindow() {
        SoonerRule rule = new SoonerRule(props);
        ScoringContext ctx = context(none(), workday);   // window: 14th 00:00 to 21st 00:00 (7 days)

        RuleScore first = rule.score(slot("00:00", "01:00"), ctx).orElseThrow();
        assertThat(first.value()).isEqualTo(1.0);
        assertThat(first.reason().key()).isEqualTo("scheduling.reason.sooner");

        RuleScore middle = rule.score(interval("2030-01-17T12:00:00Z", "2030-01-17T13:00:00Z"), ctx).orElseThrow();
        assertThat(middle.value()).isCloseTo(0.5, within(EPS));
        assertThat(middle.reason()).isNull();

        assertThat(rule.score(interval("2030-01-21T00:00:00Z", "2030-01-21T01:00:00Z"), ctx).orElseThrow().value())
                .isEqualTo(0.0);
    }

    private static SchedulingPreferences none() {
        return SchedulingPreferences.none();
    }
}
