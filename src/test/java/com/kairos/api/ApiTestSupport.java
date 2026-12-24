package com.kairos.api;

import com.jayway.jsonpath.JsonPath;
import com.kairos.security.JwtService;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

/** Shared helpers for REST API integration tests. Subclasses add the Spring Boot test annotations. */
abstract class ApiTestSupport {

    protected static final String PASSWORD = "Passw0rd!x";

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected UserRepository users;
    @Autowired
    protected PasswordEncoder passwordEncoder;
    @Autowired
    protected JwtService jwtService;

    protected User saveUser(Role role) {
        return users.saveAndFlush(User.builder()
                .email("u-" + UUID.randomUUID() + "@example.com")
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .role(role)
                .build());
    }

    /** An Authorization header value with a freshly issued access token for the user. */
    protected String bearer(User user) {
        return "Bearer " + jwtService.issueAccessToken(user).value();
    }

    protected static String uniqueName(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    protected static String field(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }
}
