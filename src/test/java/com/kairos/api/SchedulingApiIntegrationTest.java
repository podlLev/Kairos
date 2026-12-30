package com.kairos.api;

import com.kairos.user.Role;
import com.kairos.user.User;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slot suggestions through the REST API. Users are in UTC; their default day is 09:00-18:00Z (Monday 2030-01-14). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SchedulingApiIntegrationTest extends ApiTestSupport {

    private static final String DAY_START = "2030-01-14T00:00:00Z";
    private static final String DAY_END = "2030-01-15T00:00:00Z";

    @Test
    void suggestsDistinctSlotsThatAvoidBusyTimeAndExplainsThem() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        busy(anna, "2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z");
        busy(anna, "2030-01-14T14:00:00Z", "2030-01-14T15:00:00Z");
        String id = createMeeting(organizer, 60, List.of(anna));

        // Anna is free 09-10, 11-14 and 15-18, so a one-hour slot can only start at these times.
        List<String> allowedStarts = new ArrayList<>();
        allowedStarts.add("2030-01-14T09:00:00Z");
        for (int minutes = 11 * 60; minutes <= 13 * 60; minutes += 15) {
            allowedStarts.add(String.format("2030-01-14T%02d:%02d:00Z", minutes / 60, minutes % 60));
        }
        for (int minutes = 15 * 60; minutes <= 17 * 60; minutes += 15) {
            allowedStarts.add(String.format("2030-01-14T%02d:%02d:00Z", minutes / 60, minutes % 60));
        }

        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[*].start", Matchers.everyItem(Matchers.in(allowedStarts))))
                .andExpect(jsonPath("$[0].score").value(greaterThan(50.0)))
                .andExpect(jsonPath("$[0].explanation").value(containsString("Усі учасники вільні")))
                .andExpect(jsonPath("$[0].selected").value(false));

        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.status").value("PROPOSED"));
        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void aPreferredTimeOfDayPutsMatchingSlotsFirstAndANewSearchReplacesTheOldOne() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        busy(anna, "2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z");
        busy(anna, "2030-01-14T14:00:00Z", "2030-01-14T15:00:00Z");
        String id = createMeeting(organizer, 60, List.of(anna));
        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}").andExpect(status().isOk());

        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\",\"limit\":3,"
                + "\"preferences\":{\"preferredFrom\":\"13:00\",\"preferredTo\":\"17:00\"}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].start").value("2030-01-14T13:00:00Z"))
                .andExpect(jsonPath("$[0].explanation").value(containsString("бажаному часу")));

        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void selectingAProposalConfirmsTheMeetingAtThatTime() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String id = createMeeting(organizer, 60, List.of(anna));
        MvcResult suggestions = suggest(organizer, id,
                "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\",\"limit\":2}")
                .andExpect(status().isOk()).andReturn();
        String proposalId = field(suggestions, "$[0].id");
        String start = field(suggestions, "$[0].start");

        mockMvc.perform(post("/api/meetings/" + id + "/proposals/" + proposalId + "/select")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.start").value(start));

        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$[?(@.selected==true)].id").value(Matchers.contains(proposalId)));
        mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.content[0].type").value("MEETING_INVITATION"));
    }

    @Test
    void changingParticipantsOrDurationInvalidatesTheProposals() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User boris = saveUser(Role.USER);
        String id = createMeeting(organizer, 60, List.of(anna));
        String body = "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}";

        suggest(organizer, id, body).andExpect(status().isOk());
        mockMvc.perform(post("/api/meetings/" + id + "/participants").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + boris.getId() + "\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.length()").value(0));

        suggest(organizer, id, body).andExpect(status().isOk());
        mockMvc.perform(put("/api/meetings/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sync\",\"durationMinutes\":90}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyTheOrganizerAsksForSuggestionsButParticipantsMayReadThem() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User stranger = saveUser(Role.USER);
        String id = createMeeting(organizer, 60, List.of(anna));
        String body = "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}";
        suggest(organizer, id, body).andExpect(status().isOk());

        suggest(anna, id, body).andExpect(status().isForbidden());
        suggest(stranger, id, body).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + id + "/proposals").header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/meetings/" + id + "/proposals")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        String id = createMeeting(organizer, 60, List.of(anna));

        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\",\"limit\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.limit").exists());
        suggest(organizer, id, "{\"to\":\"" + DAY_END + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.from").exists());
        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"2030-03-20T00:00:00Z\"}")
                .andExpect(status().isBadRequest());
        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END
                + "\",\"preferences\":{\"preferredFrom\":\"13:00\"}}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNothingAndKeepsTheDraftWhenEveryoneIsBusy() throws Exception {
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        busy(anna, "2030-01-14T00:00:00Z", "2030-01-15T00:00:00Z");
        String id = createMeeting(organizer, 60, List.of(anna));

        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/meetings/" + id).header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void timesWhenTheRoomIsAlreadyBookedAreNotSuggested() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User organizer = saveUser(Role.USER);
        User anna = saveUser(Role.USER);
        User otherOrganizer = saveUser(Role.USER);
        User boris = saveUser(Role.USER);
        String roomId = field(mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + uniqueName("room") + "\",\"capacity\":5}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isCreated()).andReturn(), "$.id");

        // Another meeting occupies the room from 09:00 to 17:00.
        String blocker = field(mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"All day\",\"durationMinutes\":480,\"roomId\":\"" + roomId
                                + "\",\"participantUserIds\":[\"" + boris.getId() + "\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherOrganizer)))
                .andExpect(status().isCreated()).andReturn(), "$.id");
        mockMvc.perform(post("/api/meetings/" + blocker + "/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"start\":\"2030-01-14T09:00:00Z\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherOrganizer)))
                .andExpect(status().isOk());

        String id = field(mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Sync\",\"durationMinutes\":60,\"roomId\":\"" + roomId
                                + "\",\"participantUserIds\":[\"" + anna.getId() + "\"]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isCreated()).andReturn(), "$.id");

        suggest(organizer, id, "{\"from\":\"" + DAY_START + "\",\"to\":\"" + DAY_END + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].start").value("2030-01-14T17:00:00Z"));
    }

    private ResultActions suggest(User actor, String meetingId, String json) throws Exception {
        return mockMvc.perform(post("/api/meetings/" + meetingId + "/suggest-slots")
                .contentType(MediaType.APPLICATION_JSON).content(json)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    private String createMeeting(User organizer, int duration, List<User> participants) throws Exception {
        String ids = participants.stream().map(user -> "\"" + user.getId() + "\"").collect(Collectors.joining(","));
        return field(mockMvc.perform(post("/api/meetings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + uniqueName("Sync") + "\",\"durationMinutes\":" + duration
                                + ",\"participantUserIds\":[" + ids + "]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(organizer)))
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    private void busy(User user, String start, String end) throws Exception {
        mockMvc.perform(post("/api/availability/busy-slots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"start\":\"" + start + "\",\"end\":\"" + end + "\",\"type\":\"PERSONAL\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isCreated());
    }
}
