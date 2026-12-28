package com.kairos.notification;

import com.kairos.common.config.I18nConfig;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notifications;
    @Mock
    private UserRepository users;
    @Mock
    private NotificationMapper mapper;
    @Mock
    private EntityManager entityManager;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, users, new I18nConfig().messageSource(), mapper, entityManager);
    }

    @Test
    void rendersEachNotificationInTheLanguageOfItsRecipient() {
        User ukrainian = user("uk", "Europe/Kyiv");
        User english = user("en", "UTC");
        when(users.findAllById(any())).thenReturn(List.of(ukrainian, english));

        service.create(new NotificationEvent(NotificationType.MEETING_INVITATION, "notification.meeting.invitation",
                null, Instant.parse("2030-01-14T10:00:00Z"), List.of("Sprint review", "Anna"),
                Set.of(ukrainian.getId(), english.getId())));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(2)).save(saved.capture());
        String ukText = textFor(saved.getAllValues(), ukrainian);
        String enText = textFor(saved.getAllValues(), english);

        assertThat(ukText).contains("запрошує").contains("Sprint review").contains("Anna").contains("2030");
        assertThat(enText).contains("invited you").contains("Sprint review").contains("Anna").contains("2030");
    }

    @Test
    void usesTheRecipientsTimeZoneForTheDate() {
        User kyiv = user("en", "Europe/Kyiv");
        User utc = user("en", "UTC");
        when(users.findAllById(any())).thenReturn(List.of(kyiv, utc));

        service.create(new NotificationEvent(NotificationType.MEETING_UPDATED, "notification.meeting.updated",
                null, Instant.parse("2030-01-14T10:00:00Z"), List.of("Sync"), Set.of(kyiv.getId(), utc.getId())));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(2)).save(saved.capture());
        assertThat(textFor(saved.getAllValues(), kyiv)).contains("12:00");
        assertThat(textFor(saved.getAllValues(), utc)).contains("10:00");
    }

    @Test
    void doesNothingWithoutRecipients() {
        service.create(new NotificationEvent(NotificationType.SYSTEM, "notification.meeting.updated",
                null, null, List.of("x"), Set.of()));

        verify(notifications, never()).save(any());
    }

    @Test
    void markReadRejectsNotificationsOfOtherUsers() {
        User owner = user("uk", "UTC");
        Notification notification = Notification.builder().user(owner).type(NotificationType.SYSTEM).message("m").build();
        UUID id = UUID.randomUUID();
        when(notifications.findById(id)).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> service.markRead(UUID.randomUUID(), id)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(notification.isRead()).isFalse();
    }

    @Test
    void markReadMarksTheNotificationOfTheOwner() {
        User owner = user("uk", "UTC");
        Notification notification = Notification.builder().user(owner).type(NotificationType.SYSTEM).message("m").build();
        UUID id = UUID.randomUUID();
        when(notifications.findById(id)).thenReturn(Optional.of(notification));

        service.markRead(owner.getId(), id);

        assertThat(notification.isRead()).isTrue();
    }

    private static String textFor(List<Notification> saved, User recipient) {
        return saved.stream().filter(n -> n.getUser() == recipient).findFirst().orElseThrow().getMessage();
    }

    private static User user(String locale, String timeZone) {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x")
                .fullName("Test").locale(locale).timeZone(timeZone).build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
