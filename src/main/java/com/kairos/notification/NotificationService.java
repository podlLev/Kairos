package com.kairos.notification;

import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.common.web.PageResponse;
import com.kairos.common.web.SortValidator;
import com.kairos.meeting.Meeting;
import com.kairos.notification.dto.NotificationResponse;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Creates in-app notifications from events and serves them to their owners. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<String> SORTABLE = Set.of("createdAt");
    private static final int MAX_MESSAGE_LENGTH = 500;

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final MessageSource messages;
    private final NotificationMapper mapper;
    private final EntityManager entityManager;

    /** Stores one notification per recipient, written in that recipient's language and time zone. */
    @Transactional
    public void create(NotificationEvent event) {
        if (event.recipientIds().isEmpty()) {
            return;
        }
        Meeting meeting = event.meetingId() == null ? null : entityManager.getReference(Meeting.class, event.meetingId());
        for (User recipient : users.findAllById(event.recipientIds())) {
            notifications.save(Notification.builder()
                    .user(recipient)
                    .meeting(meeting)
                    .type(event.type())
                    .message(render(event, recipient))
                    .build());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID userId, boolean unreadOnly, Pageable pageable) {
        Pageable safe = SortValidator.restrict(pageable, SORTABLE, Sort.by("createdAt").descending());
        Page<Notification> page = unreadOnly
                ? notifications.findByUserIdAndReadFalse(userId, safe)
                : notifications.findByUserId(userId, safe);
        return PageResponse.from(page.map(mapper::toResponse));
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markRead(UUID userId, UUID notificationId) {
        Notification notification = notifications.findById(notificationId)
                .filter(found -> found.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notification.setRead(true);
        return mapper.toResponse(notification);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return notifications.markAllRead(userId);
    }

    private String render(NotificationEvent event, User recipient) {
        Locale locale = Locale.forLanguageTag(recipient.getLocale());
        List<Object> arguments = new ArrayList<>(event.args());
        if (event.when() != null) {
            arguments.add(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(locale)
                    .format(event.when().atZone(ZoneId.of(recipient.getTimeZone()))));
        }
        String text = messages.getMessage(event.messageKey(), arguments.toArray(), locale);
        return text.length() <= MAX_MESSAGE_LENGTH ? text : text.substring(0, MAX_MESSAGE_LENGTH - 1) + "\u2026";
    }
}
