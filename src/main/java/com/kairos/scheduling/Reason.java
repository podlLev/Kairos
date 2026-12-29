package com.kairos.scheduling;

import java.util.List;

/** Something worth telling the user about a slot: a message key and its arguments. */
public record Reason(String key, List<Object> args) {

    public static Reason of(String key, Object... args) {
        return new Reason(key, List.of(args));
    }
}
