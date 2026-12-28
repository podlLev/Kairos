package com.kairos.api;

import com.kairos.notification.NotificationEvent;
import com.kairos.notification.NotificationType;
import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationApiIntegrationTest extends ApiTestSupport {

    @Autowired
    private ApplicationEventPublisher publisher;

    @Test
    void usersSeeOnlyTheirOwnNotificationsInTheirOwnLanguage() throws Exception {
        User ukrainian = saveUser(Role.USER);
        User other = saveUser(Role.USER);
        publish(ukrainian, "notification.participant.accepted", List.of("Anna", "Review"));

        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(ukrainian)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].read").value(false))
                .andExpect(jsonPath("$.content[0].message").value(containsString("прийняв")));
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void markingOneAndAllAsReadUpdatesTheUnreadCount() throws Exception {
        User user = saveUser(Role.USER);
        publish(user, "notification.participant.accepted", List.of("Anna", "One"));
        publish(user, "notification.participant.declined", List.of("Boris", "Two"));

        MvcResult list = mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andReturn();
        String firstId = field(list, "$.content[0].id");

        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.count").value(2));
        mockMvc.perform(post("/api/notifications/" + firstId + "/read").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get("/api/notifications?unreadOnly=true").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(post("/api/notifications/read-all").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void aUserCannotMarkSomeoneElsesNotificationAsRead() throws Exception {
        User owner = saveUser(Role.USER);
        User other = saveUser(Role.USER);
        publish(owner, "notification.participant.accepted", List.of("Anna", "One"));
        String id = field(mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andReturn(), "$.content[0].id");

        mockMvc.perform(post("/api/notifications/" + id + "/read").header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsSortingByAFieldOtherThanTheCreationTime() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(get("/api/notifications?sort=message").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());
    }

    private void publish(User recipient, String messageKey, List<String> args) {
        publisher.publishEvent(new NotificationEvent(
                NotificationType.PARTICIPANT_RESPONDED, messageKey, null, null, args, List.of(recipient.getId())));
    }
}
