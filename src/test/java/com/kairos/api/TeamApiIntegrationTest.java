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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TeamApiIntegrationTest extends ApiTestSupport {

    @Test
    void administratorCreatesTeamAndDuplicateNameIsRejected() throws Exception {
        User admin = saveUser(Role.ADMIN);
        String name = uniqueName("team");

        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"description\":\"Core team\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.moderator").doesNotExist());

        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name.toUpperCase() + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void moderatorWhoCreatesATeamBecomesItsModerator() throws Exception {
        User moderator = saveUser(Role.MODERATOR);

        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + uniqueName("team") + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.moderator.id").value(moderator.getId().toString()));
    }

    @Test
    void plainUserCannotUseTeamEndpoints() throws Exception {
        User user = saveUser(Role.USER);

        mockMvc.perform(get("/api/teams").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + uniqueName("team") + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isForbidden());
    }

    @Test
    void moderatorManagesOnlyTheirOwnTeam() throws Exception {
        User owner = saveUser(Role.MODERATOR);
        User stranger = saveUser(Role.MODERATOR);
        String teamId = createTeam(owner);

        mockMvc.perform(put("/api/teams/" + teamId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + uniqueName("renamed") + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isForbidden());

        String newName = uniqueName("renamed");
        mockMvc.perform(put("/api/teams/" + teamId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + newName + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(newName));
    }

    @Test
    void memberLifecycle() throws Exception {
        User moderator = saveUser(Role.MODERATOR);
        User member = saveUser(Role.USER);
        String teamId = createTeam(moderator);

        mockMvc.perform(put("/api/teams/" + teamId + "/members/" + member.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(teamId));

        mockMvc.perform(get("/api/teams/" + teamId + "/members").header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(member.getId().toString()));

        mockMvc.perform(delete("/api/teams/" + teamId + "/members/" + member.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/teams/" + teamId + "/members").header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void onlyAdministratorMovesAMemberFromAnotherTeam() throws Exception {
        User moderatorA = saveUser(Role.MODERATOR);
        User moderatorB = saveUser(Role.MODERATOR);
        User admin = saveUser(Role.ADMIN);
        User member = saveUser(Role.USER);
        String teamA = createTeam(moderatorA);
        String teamB = createTeam(moderatorB);

        mockMvc.perform(put("/api/teams/" + teamA + "/members/" + member.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderatorA)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/teams/" + teamB + "/members/" + member.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(moderatorB)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/teams/" + teamB + "/members/" + member.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(teamB));
    }

    @Test
    void moderatorMustHaveModeratorOrAdminRole() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User plain = saveUser(Role.USER);
        User moderator = saveUser(Role.MODERATOR);
        String teamId = createTeam(admin);

        mockMvc.perform(put("/api/teams/" + teamId + "/moderator").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moderatorId\":\"" + plain.getId() + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/teams/" + teamId + "/moderator").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moderatorId\":\"" + moderator.getId() + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderator.id").value(moderator.getId().toString()));
    }

    @Test
    void onlyAdministratorDeletesTeams() throws Exception {
        User admin = saveUser(Role.ADMIN);
        User moderator = saveUser(Role.MODERATOR);
        String teamId = createTeam(moderator);

        mockMvc.perform(delete("/api/teams/" + teamId).header(HttpHeaders.AUTHORIZATION, bearer(moderator)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/teams/" + teamId).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/teams/" + teamId).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchByNameFindsTheTeam() throws Exception {
        User admin = saveUser(Role.ADMIN);
        String name = uniqueName("searchable");
        createTeamNamed(admin, name);

        mockMvc.perform(get("/api/teams").param("q", name).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value(name));
    }

    private String createTeam(User creator) throws Exception {
        return field(createTeamNamed(creator, uniqueName("team")), "$.id");
    }

    private MvcResult createTeamNamed(User creator, String name) throws Exception {
        return mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer(creator)))
                .andExpect(status().isCreated())
                .andReturn();
    }
}
