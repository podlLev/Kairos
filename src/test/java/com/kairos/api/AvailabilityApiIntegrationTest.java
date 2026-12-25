package com.kairos.api;

import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AvailabilityApiIntegrationTest extends ApiTestSupport {

    // Monday 2030-01-14; users are created in UTC, so the default day is 09:00-18:00Z.
    private static final String DAY_START = "2030-01-14T00:00:00Z";
    private static final String DAY_END = "2030-01-15T00:00:00Z";

    @Test
    void workingHoursDefaultToOfficeHoursUntilConfigured() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(get("/api/availability/working-hours").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usingDefaults").value(true))
                .andExpect(jsonPath("$.timeZone").value("UTC"))
                .andExpect(jsonPath("$.days.length()").value(5));
    }

    @Test
    void userReplacesWorkingHoursRepeatedly() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(put("/api/availability/working-hours").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[{\"dayOfWeek\":\"TUESDAY\",\"startTime\":\"08:00\",\"endTime\":\"12:00\"},"
                                + "{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"10:00\",\"endTime\":\"14:00\"}]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usingDefaults").value(false))
                .andExpect(jsonPath("$.days[0].dayOfWeek").value("MONDAY"))
                .andExpect(jsonPath("$.days[0].startTime").value(startsWith("10:00")));

        mockMvc.perform(put("/api/availability/working-hours").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[{\"dayOfWeek\":\"FRIDAY\",\"startTime\":\"09:00\",\"endTime\":\"13:00\"}]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/availability/working-hours").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.usingDefaults").value(false))
                .andExpect(jsonPath("$.days.length()").value(1))
                .andExpect(jsonPath("$.days[0].dayOfWeek").value("FRIDAY"));
    }

    @Test
    void rejectsInvalidWorkingHours() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(put("/api/availability/working-hours").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"12:00\",\"endTime\":\"09:00\"}]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/availability/working-hours").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"09:00\",\"endTime\":\"12:00\"},"
                                + "{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"13:00\",\"endTime\":\"17:00\"}]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/availability/working-hours").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[]}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.days").exists());
    }

    @Test
    void busySlotLifecycle() throws Exception {
        User user = saveUser(Role.USER);

        MvcResult created = mockMvc.perform(post("/api/availability/busy-slots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotJson("2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z", "PERSONAL"))
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PERSONAL"))
                .andExpect(jsonPath("$.title").value("Dentist"))
                .andReturn();
        String id = field(created, "$.id");

        mockMvc.perform(get("/api/availability/busy-slots").param("from", DAY_START).param("to", DAY_END)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(delete("/api/availability/busy-slots/" + id).header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/availability/busy-slots").param("from", DAY_START).param("to", DAY_END)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsInvalidBusySlots() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(post("/api/availability/busy-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(slotJson("2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z", "MEETING"))
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/availability/busy-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(slotJson("2030-01-14T11:00:00Z", "2030-01-14T10:00:00Z", "PERSONAL"))
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void userCannotDeleteSomeoneElsesSlot() throws Exception {
        User owner = saveUser(Role.USER);
        User other = saveUser(Role.USER);
        String id = field(mockMvc.perform(post("/api/availability/busy-slots")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotJson("2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z", "PERSONAL"))
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isCreated()).andReturn(), "$.id");

        mockMvc.perform(delete("/api/availability/busy-slots/" + id).header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());
    }

    @Test
    void freeSlotsIntersectWorkingHoursAndBusySlots() throws Exception {
        User anna = saveUser(Role.USER);
        User boris = saveUser(Role.USER);
        mockMvc.perform(post("/api/availability/busy-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(slotJson("2030-01-14T10:00:00Z", "2030-01-14T12:00:00Z", "OUT_OF_OFFICE"))
                        .header(HttpHeaders.AUTHORIZATION, bearer(boris)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(anna, boris, 30))
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intervals.length()").value(2))
                .andExpect(jsonPath("$.intervals[0].start").value("2030-01-14T09:00:00Z"))
                .andExpect(jsonPath("$.intervals[0].end").value("2030-01-14T10:00:00Z"))
                .andExpect(jsonPath("$.intervals[0].minutes").value(60))
                .andExpect(jsonPath("$.intervals[1].start").value("2030-01-14T12:00:00Z"))
                .andExpect(jsonPath("$.intervals[1].end").value("2030-01-14T18:00:00Z"));

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(anna, boris, 90))
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(jsonPath("$.intervals.length()").value(1))
                .andExpect(jsonPath("$.intervals[0].start").value("2030-01-14T12:00:00Z"));
    }

    @Test
    void freeSlotsValidateTheRequest() throws Exception {
        User anna = saveUser(Role.USER);

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(anna, anna, 1)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content(freeSlotsJson(anna, anna, 1))
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.durationMinutes").exists());

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + java.util.UUID.randomUUID() + "\"],\"from\":\"" + DAY_START
                                + "\",\"to\":\"" + DAY_END + "\",\"durationMinutes\":30}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/availability/free-slots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + anna.getId() + "\"],\"from\":\"" + DAY_START
                                + "\",\"to\":\"2030-03-15T00:00:00Z\",\"durationMinutes\":30}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(anna)))
                .andExpect(status().isBadRequest());
    }

    private static String slotJson(String start, String end, String type) {
        return "{\"start\":\"" + start + "\",\"end\":\"" + end + "\",\"type\":\"" + type + "\",\"title\":\"Dentist\"}";
    }

    private static String freeSlotsJson(User first, User second, int durationMinutes) {
        return "{\"userIds\":[\"" + first.getId() + "\",\"" + second.getId() + "\"],\"from\":\"" + DAY_START
                + "\",\"to\":\"" + DAY_END + "\",\"durationMinutes\":" + durationMinutes + "}";
    }
}
