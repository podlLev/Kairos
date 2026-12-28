package com.kairos.meeting;

import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns the ids and e-mail addresses from a request into attendees. An e-mail that belongs to a
 * registered user becomes that user, so nobody is invited twice; all other e-mails are external.
 */
@Component
@RequiredArgsConstructor
public class ParticipantResolver {

    private final UserRepository users;

    /** Registered users (without the organizer) and lower-cased external e-mails, without duplicates. */
    public record Attendees(List<User> internal, List<String> external) {

        public int size() {
            return internal.size() + external.size();
        }
    }

    public Attendees resolve(Collection<UUID> userIds, Collection<String> emails, UUID organizerId) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (userIds != null) {
            ids.addAll(userIds);
        }
        ids.remove(organizerId);

        Map<UUID, User> internal = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            List<User> found = users.findAllById(ids);
            if (found.size() != ids.size()) {
                throw new ResourceNotFoundException("One or more users were not found");
            }
            found.forEach(user -> internal.put(user.getId(), user));
        }

        Set<String> normalized = emails == null ? Set.of() : emails.stream()
                .filter(Objects::nonNull)
                .map(email -> email.trim().toLowerCase(Locale.ROOT))
                .filter(email -> !email.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> external = new ArrayList<>();
        if (!normalized.isEmpty()) {
            Map<String, User> registered = users.findByLowerEmailIn(normalized).stream()
                    .collect(Collectors.toMap(user -> user.getEmail().toLowerCase(Locale.ROOT), Function.identity()));
            for (String email : normalized) {
                User user = registered.get(email);
                if (user == null) {
                    external.add(email);
                } else if (!user.getId().equals(organizerId)) {
                    internal.putIfAbsent(user.getId(), user);
                }
            }
        }
        return new Attendees(new ArrayList<>(internal.values()), external);
    }
}
