package com.kairos.scheduling;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns the reasons collected by the rules into one readable sentence in the user's language. */
@Component
@RequiredArgsConstructor
public class ExplanationRenderer {

    private final MessageSource messages;

    public String render(List<Reason> reasons, int checkedParticipants, int externalParticipants, Locale locale) {
        List<String> parts = new ArrayList<>();
        parts.add(messages.getMessage("scheduling.reason.free_all", new Object[]{checkedParticipants}, locale));
        for (Reason reason : reasons) {
            parts.add(messages.getMessage(reason.key(), reason.args().toArray(), locale));
        }
        if (externalParticipants > 0) {
            parts.add(messages.getMessage("scheduling.reason.external", new Object[]{externalParticipants}, locale));
        }
        return String.join("; ", parts);
    }
}
