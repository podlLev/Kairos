package com.kairos.scheduling;

import com.kairos.common.config.I18nConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class ExplanationRendererTest {

    private final ExplanationRenderer renderer = new ExplanationRenderer(new I18nConfig().messageSource());

    private final List<Reason> reasons = List.of(
            Reason.of("scheduling.reason.comfort.good", "10:00", "16:00"),
            Reason.of("scheduling.reason.fragmentation.bad", 45L));

    @Test
    void rendersInEnglish() {
        String text = renderer.render(reasons, 3, 0, Locale.forLanguageTag("en"));

        assertThat(text).isEqualTo("All participants are free (3); Within core hours (10:00-16:00) for everyone; "
                + "Leaves a gap shorter than 45 minutes in the schedule of some participants");
    }

    @Test
    void rendersInUkrainian() {
        String text = renderer.render(reasons, 3, 0, Locale.forLanguageTag("uk"));

        assertThat(text).startsWith("Усі учасники вільні (3)").contains("10:00-16:00").contains("45 хв");
    }

    @Test
    void mentionsExternalParticipantsWhoseCalendarsCannotBeChecked() {
        String text = renderer.render(List.of(), 2, 1, Locale.forLanguageTag("en"));

        assertThat(text).isEqualTo("All participants are free (2); 1 external participant(s) cannot be checked");
    }
}
