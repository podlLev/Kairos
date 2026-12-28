package com.kairos.api;

import com.jayway.jsonpath.JsonPath;
import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The whole meeting lifecycle through the REST API. Users are in UTC; their default day is 09:00-18:00Z. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeetingApiIntegrationTest extends ApiTestSupport {

    // Monday 2030-01-14
    private static final String START = "2030-01-14T10:00:00Z";
    private static final String END = "2030-01-14T11:00:00Z";
    private static final String DAY_START = "2030-01-14T00:00:00Z";
    private static final String DAY_END = "2030-01-15T00:00:00Z";

    @Test
    void createsADraftWithTheOrganizerAcceptedAndOthersPending() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);

        mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson("Sprint review", 60, null, List.of(anna), List.of("client@example.org")))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.organizer.id").value(organizer.getId().toString()))
                .andExpect(jsonPath("$.start").doesNotExist())
                .andExpect(jsonPath("$.participants.length()").value(3))
                .andExpect(jsonPath("$.participants[*].status", hasItems("ACCEPTED", "PENDING")))
                .andExpect(jsonPath("$.participants[*].externalEmail", hasItem("client@example.org")));
    }

    @Test
    void anEmailOfARegisteredUserBecomesThatParticipant() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);

        mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson("Sync", 30, null, List.of(), List.of(anna.getEmail().toUpperCase())))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.participants.length()").value(2))
                .andExpect(jsonPath("$.participants[*].user.id", hasItem(anna.getId().toString())));
    }

    @Test
    void rejectsAnInvalidRequest() throws Exception {
        User organizer = saveUser(Role.USER);

        mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"durationMinutes\":1}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.durationMinutes").exists());

        mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sync\",\"durationMinutes\":30,\"participantUserIds\":[\""
                                + UUID.randomUUID() + "\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyOrganizerParticipantsAndAdministratorsSeeAMeeting() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User stranger = saveUser(Role.USER);
        User admin = saveUser(Role.ADMIN);
        String id = createMeeting(organizer, meetingJson("Secret", 30, null, List.of(anna), List.of()));

        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/meetings/" + id)).andExpect(status().isUnauthorized());
    }

    @Test
    void listContainsMyMeetingsOnlyAndCanBeFilteredByStatus() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User stranger = saveUser(Role.USER);
        String id = createMeeting(organizer, meetingJson("Mine", 30, null, List.of(anna), List.of()));

        mockMvc.perform(get("/api/meetings?size=100").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
        mockMvc.perform(get("/api/meetings?size=100").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
        mockMvc.perform(get("/api/meetings?size=100").header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(id))));
        mockMvc.perform(get("/api/meetings?status=CONFIRMED&size=100").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(id))));
        mockMvc.perform(get("/api/meetings?status=DRAFT&size=100").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));
    }

    @Test
    void confirmingBlocksCalendarsAndInvitesParticipantsInTheirLanguage() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String title = uniqueName("Review");
        String id = createMeeting(organizer, meetingJson(title, 60, null, List.of(anna), List.of()));

        confirm(organizer, id, START)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.start").value(START))
                .andExpect(jsonPath("$.end").value(END));

        // The hour is no longer free for either of them.
        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(List.of(organizer, anna), 30))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.intervals.length()").value(2))
                .andExpect(jsonPath("$.intervals[0].end").value(START))
                .andExpect(jsonPath("$.intervals[1].start").value(END));

        // Anna (Ukrainian by default) gets an invitation; the organizer is not notified of their own action.
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("MEETING_INVITATION"))
                .andExpect(jsonPath("$.content[0].message").value(containsString(title)))
                .andExpect(jsonPath("$.content[0].message").value(containsString("запрошує")))
                .andExpect(jsonPath("$.content[0].meetingId").value(id));
        mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void confirmingFailsWhenAParticipantIsBusyAndLeavesTheDraftUntouched() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        mockMvc.perform(post("/api/availability/busy-slots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"start\":\"" + START + "\",\"end\":\"" + END + "\",\"type\":\"PERSONAL\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isCreated());
        String id = createMeeting(organizer, meetingJson("Sync", 60, null, List.of(anna), List.of()));

        confirm(organizer, id, START).andExpect(status().isConflict());

        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void aPersonCannotBeBookedInTwoMeetingsAtTheSameTime() throws Exception {
        User first = saveUser(Role.USER);
        User second = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String firstId = createMeeting(first, meetingJson("One", 60, null, List.of(anna), List.of()));
        String secondId = createMeeting(second, meetingJson("Two", 60, null, List.of(anna), List.of()));

        confirm(first, firstId, START).andExpect(status().isOk());
        confirm(second, secondId, START).andExpect(status().isConflict());
        confirm(second, secondId, "2030-01-14T11:00:00Z").andExpect(status().isOk());
    }

    @Test
    void confirmingRejectsAPastStartAndAMeetingWithoutOtherParticipants() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String withAnna = createMeeting(organizer, meetingJson("Sync", 30, null, List.of(anna), List.of()));
        String alone = createMeeting(organizer, meetingJson("Solo", 30, null, List.of(), List.of()));

        confirm(organizer, withAnna, "2020-01-13T10:00:00Z").andExpect(status().isBadRequest());
        confirm(organizer, alone, START).andExpect(status().isBadRequest());
    }

    @Test
    void decliningAndAcceptingAgainFollowTheCalendar() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String title = uniqueName("Planning");
        String id = createMeeting(organizer, meetingJson(title, 60, null, List.of(anna), List.of()));
        confirm(organizer, id, START).andExpect(status().isOk());

        respond(anna, id, "DECLINED").andExpect(status().isOk());

        // Anna's hour is free again.
        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(List.of(anna), 30))
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.intervals.length()").value(1));
        // The organizer is told, in Ukrainian.
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("PARTICIPANT_RESPONDED"))
                .andExpect(jsonPath("$.content[0].message").value(containsString("відхилив")));

        respond(anna, id, "ACCEPTED").andExpect(status().isOk());
        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(List.of(anna), 30))
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.intervals.length()").value(2));
    }

    @Test
    void onlyInvitedParticipantsCanRespondToAConfirmedMeeting() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User stranger = saveUser(Role.USER);
        String id = createMeeting(organizer, meetingJson("Sync", 60, null, List.of(anna), List.of()));

        respond(anna, id, "ACCEPTED").andExpect(status().isConflict());   // not confirmed yet
        confirm(organizer, id, START).andExpect(status().isOk());
        respond(stranger, id, "ACCEPTED").andExpect(status().isNotFound());
        respond(organizer, id, "DECLINED").andExpect(status().isBadRequest());
        respond(anna, id, "PENDING").andExpect(status().isBadRequest());
    }

    @Test
    void cancellingFreesCalendarsAndNotifiesParticipants() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String id = createMeeting(organizer, meetingJson(uniqueName("Cancelled"), 60, null, List.of(anna), List.of()));
        confirm(organizer, id, START).andExpect(status().isOk());

        mockMvc.perform(post("/api/meetings/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/meetings/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(post("/api/meetings/" + id + "/cancel").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(List.of(organizer, anna), 30))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.intervals.length()").value(1));
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].type", hasItems("MEETING_INVITATION", "MEETING_CANCELLED")));
    }

    @Test
    void onlyTheOrganizerCanChangeAMeeting() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User stranger = saveUser(Role.USER);
        String id = createMeeting(organizer, meetingJson("Sync", 60, null, List.of(anna), List.of()));
        String update = "{\"title\":\"Renamed\",\"durationMinutes\":45}";

        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON).content(update)
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isForbidden());
        confirm(anna, id, START).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON).content(update)
                        .header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON).content(update)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed"))
                .andExpect(jsonPath("$.durationMinutes").value(45));
    }

    @Test
    void updatingAConfirmedMeetingNotifiesParticipantsAndKeepsTheTime() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String id = createMeeting(organizer, meetingJson("Old title", 60, null, List.of(anna), List.of()));
        confirm(organizer, id, START).andExpect(status().isOk());

        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New title\",\"durationMinutes\":60}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.start").value(START));
        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New title\",\"durationMinutes\":90}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.content[*].type", hasItems("MEETING_INVITATION", "MEETING_UPDATED")));
    }

    @Test
    void participantsCanBeManagedOnlyWhileTheMeetingIsADraft() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User boris = saveUser(Role.USER);
        MvcResult created = create(organizer, meetingJson("Sync", 60, null, List.of(anna), List.of("client@example.org")));
        String id = field(created, "$.id");
        List<String> clientRow = JsonPath.read(created.getResponse().getContentAsString(),
                "$.participants[?(@.externalEmail=='client@example.org')].id");
        List<String> organizerRow = JsonPath.read(created.getResponse().getContentAsString(),
                "$.participants[?(@.user.id=='" + organizer.getId() + "')].id");

        mockMvc.perform(post("/api/meetings/" + id + "/participants").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + boris.getId() + "\",\"" + anna.getId() + "\"],\"emails\":[\"new@example.org\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants.length()").value(5));

        mockMvc.perform(post("/api/meetings/" + id + "/participants").contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/meetings/" + id + "/participants/" + organizerRow.get(0))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/meetings/" + id + "/participants/" + clientRow.get(0))
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.participants.length()").value(4));

        confirm(organizer, id, START).andExpect(status().isOk());
        mockMvc.perform(post("/api/meetings/" + id + "/participants").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emails\":[\"late@example.org\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isConflict());
    }

    @Test
    void aRoomCannotBeDoubleBookedOrOverfilled() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User organizerOne = saveUser(Role.USER);
        User organizerTwo = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User boris = saveUser(Role.USER);
        User carol = saveUser(Role.USER);
        String roomId = field(mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + uniqueName("room") + "\",\"capacity\":2}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isCreated()).andReturn(), "$.id");

        String first = createMeeting(organizerOne, meetingJson("First", 60, UUID.fromString(roomId), List.of(anna), List.of()));
        String clash = createMeeting(organizerTwo, meetingJson("Clash", 60, UUID.fromString(roomId), List.of(boris), List.of()));
        String crowded = createMeeting(organizerTwo,
                meetingJson("Crowded", 60, UUID.fromString(roomId), List.of(boris, carol), List.of()));

        confirm(organizerOne, first, START).andExpect(status().isOk());
        confirm(organizerTwo, clash, START).andExpect(status().isConflict());
        confirm(organizerTwo, crowded, "2030-01-14T13:00:00Z").andExpect(status().isBadRequest());
        confirm(organizerTwo, clash, "2030-01-14T13:00:00Z").andExpect(status().isOk());
    }

    private String createMeeting(User organizer, String json) throws Exception {
        return field(create(organizer, json), "$.id");
    }

    private MvcResult create(User organizer, String json) throws Exception {
        return mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON).content(json)
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private ResultActions confirm(User actor, String meetingId, String start) throws Exception {
        return mockMvc.perform(post("/api/meetings/" + meetingId + "/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"start\":\"" + start + "\"}")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private ResultActions respond(User actor, String meetingId, String answer) throws Exception {
        return mockMvc.perform(post("/api/meetings/" + meetingId + "/respond").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + answer + "\"}")
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private static String meetingJson(String title, int duration, UUID roomId, List<User> participants, List<String> emails) {
        String ids = participants.stream().map(user -> "\"" + user.getId() + "\"").collect(Collectors.joining(","));
        String mails = emails.stream().map(email -> "\"" + email + "\"").collect(Collectors.joining(","));
        return "{\"title\":\"" + title + "\",\"durationMinutes\":" + duration
                + (roomId == null ? "" : ",\"roomId\":\"" + roomId + "\"")
                + ",\"participantUserIds\":[" + ids + "],\"externalEmails\":[" + mails + "]}";
    }

    private static String freeSlotsJson(List<User> users, int durationMinutes) {
        String ids = users.stream().map(user -> "\"" + user.getId() + "\"").collect(Collectors.joining(","));
        return "{\"userIds\":[" + ids + "],\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END
                + "\",\"durationMinutes\":" + durationMinutes + "}";
    }
}
