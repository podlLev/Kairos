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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoomApiIntegrationTest extends ApiTestSupport {

    @Test
    void anySignedInUserBrowsesRoomsButOnlyStaffCreateThem() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(get("/api/rooms")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/rooms").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson(uniqueName("room"), 10, null))
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden());
    }

    @Test
    void moderatorCreatesRoomAndValidationIsEnforced() throws Exception {
        User moderator = saveUser(Role.MODERATOR);
        String name = uniqueName("room");

        mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson(name, 12, null))
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.capacity").value(12))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson(name, 12, null))
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson(uniqueName("room"), 0, null))
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.capacity").exists());
    }

    @Test
    void filtersByMinimumCapacityAndActiveFlag() throws Exception {
        User admin = saveUser(Role.ADMIN);
        String big = uniqueName("big");
        String small = uniqueName("small");
        String inactive = uniqueName("inactive");
        createRoom(admin, roomJson(big, 900, true));
        createRoom(admin, roomJson(small, 5, true));
        createRoom(admin, roomJson(inactive, 950, false));

        mockMvc.perform(get("/api/rooms?minCapacity=900&size=100").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", hasItem(big)))
                .andExpect(jsonPath("$.content[*].name", hasItem(inactive)))
                .andExpect(jsonPath("$.content[*].name", not(hasItem(small))));

        mockMvc.perform(get("/api/rooms?minCapacity=900&active=true&size=100")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(jsonPath("$.content[*].name", hasItem(big)))
                .andExpect(jsonPath("$.content[*].name", not(hasItem(inactive))));
    }

    @Test
    void updateAndDelete() throws Exception {
        User admin = saveUser(Role.ADMIN);
        String id = field(createRoom(admin, roomJson(uniqueName("room"), 8, true)), "$.id");
        String newName = uniqueName("renamed");

        mockMvc.perform(put("/api/rooms/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(roomJson(newName, 20, null))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(newName))
                .andExpect(jsonPath("$.capacity").value(20))
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(delete("/api/rooms/" + id).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/rooms/" + id).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound());
    }

    private MvcResult createRoom(User creator, String json) throws Exception {
        return mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON).content(json)
                        .header(HttpHeaders.AUTHORIZATION, bearer(creator)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private static String roomJson(String name, int capacity, Boolean active) {
        String activePart = active == null ? "" : ",\"active\":" + active;
        return "{\"name\":\"" + name + "\",\"capacity\":" + capacity + ",\"location\":\"Floor 1\"" + activePart + "}";
    }
}
