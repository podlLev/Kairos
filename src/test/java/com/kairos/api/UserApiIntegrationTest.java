package com.kairos.api;

import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserApiIntegrationTest extends ApiTestSupport {

    @Test
    void administratorListsUsersWithPaging() throws Exception {
        User admin = saveUser(Role.ADMIN);

        mockMvc.perform(get("/api/users?size=5").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(1)));
    }

    @Test
    void searchFindsUserByEmail() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User target = saveUser(Role.USER);

        mockMvc.perform(get("/api/users").param("q", target.getEmail())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value(target.getEmail()));
    }

    @Test
    void listIsRestrictedToModeratorsAndAdministrators() throws Exception {
        mockMvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, bearer(saveUser(Role.USER))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, bearer(saveUser(Role.MODERATOR))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsSortingByPasswordHash() throws Exception {
        User admin = saveUser(Role.ADMIN);

        mockMvc.perform(get("/api/users?sort=passwordHash").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void administratorCreatesUserWithRoleAndDuplicateEmailIsRejected() throws Exception {
        User admin = saveUser(Role.ADMIN);
        String email = "created-" + System.nanoTime() + "@example.com";
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\",\"fullName\":\"New Moderator\",\"role\":\"MODERATOR\"}";

        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MODERATOR"))
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void plainUserCannotCreateUsers() throws Exception {
        User user = saveUser(Role.USER);
        String body = "{\"email\":\"x@example.com\",\"password\":\"" + PASSWORD
                + "\",\"fullName\":\"X\",\"role\":\"ADMIN\"}";

        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body)
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden());
    }

    @Test
    void userReadsOnlyOwnProfileButStaffReadsAnyone() throws Exception {
        User first = saveUser(Role.USER);
        User second = saveUser(Role.USER);
        User moderator = saveUser(Role.MODERATOR);

        mockMvc.perform(get("/api/users/" + first.getId()).header(HttpHeaders.AUTHORIZATION, bearer(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(first.getEmail()));
        mockMvc.perform(get("/api/users/" + second.getId()).header(HttpHeaders.AUTHORIZATION, bearer(first)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/" + second.getId()).header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isOk());
    }

    @Test
    void userUpdatesOwnProfileAndInvalidTimeZoneIsRejected() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(put("/api/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Name\",\"timeZone\":\"Europe/Kyiv\",\"locale\":\"en\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("New Name"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Kyiv"))
                .andExpect(jsonPath("$.locale").value("en"));

        mockMvc.perform(put("/api/users/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Name\",\"timeZone\":\"Mars/Olympus\",\"locale\":\"en\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.timeZone").exists());
    }

    @Test
    void administratorCannotDemoteOrDisableThemselves() throws Exception {
        User admin = saveUser(Role.ADMIN);

        mockMvc.perform(put("/api/users/" + admin.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(adminUpdateJson("USER", true))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/" + admin.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(adminUpdateJson("ADMIN", false))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/users/" + admin.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(adminUpdateJson("ADMIN", true))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void administratorChangesRoleAndDisablesAnotherUser() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User other = saveUser(Role.USER);

        mockMvc.perform(put("/api/users/" + other.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(adminUpdateJson("MODERATOR", false))
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MODERATOR"))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void administratorDeletesAnotherUserButNotThemselves() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User other = saveUser(Role.USER);

        mockMvc.perform(delete("/api/users/" + admin.getId()).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/users/" + other.getId()).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/users/" + other.getId()).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound());
    }

    @Test
    void changingPasswordRequiresCurrentPasswordAndSignsOutEverywhere() throws Exception {
        User user = saveUser(Role.USER);
        String newPassword = "NewPassw0rd!y";
        String refreshToken = field(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.getEmail(), PASSWORD)))
                .andExpect(status().isOk()).andReturn(), "$.refreshToken");

        mockMvc.perform(post("/api/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Wrong1234\",\"newPassword\":\"" + newPassword + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + newPassword + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.getEmail(), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.getEmail(), newPassword)))
                .andExpect(status().isOk());
    }

    private static String adminUpdateJson(String role, boolean enabled) {
        return "{\"fullName\":\"Renamed\",\"timeZone\":\"UTC\",\"locale\":\"uk\",\"role\":\"" + role
                + "\",\"enabled\":" + enabled + "}";
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}
