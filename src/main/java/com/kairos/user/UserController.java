package com.kairos.user;

import com.kairos.common.web.PageResponse;
import com.kairos.common.config.OpenApiConfig;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.dto.AdminUpdateUserRequest;
import com.kairos.user.dto.CreateUserRequest;
import com.kairos.user.dto.UpdateProfileRequest;
import com.kairos.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Users")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "List users (paged, optional text search by name or e-mail)")
    public PageResponse<UserResponse> list(@RequestParam(required = false) String q,
                                           @ParameterObject Pageable pageable) {
        return userService.list(q, pageable);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user with any role")
    public UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return userService.create(request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR') or #id.toString() == authentication.name")
    @Operation(summary = "Get a user (administrators and moderators: anyone; others: only themselves)")
    public UserResponse get(@PathVariable UUID id) {
        return userService.getProfile(id);
    }

    @PutMapping("/me")
    @Operation(summary = "Update the current user's profile")
    public UserResponse updateMe(@AuthenticationPrincipal Jwt jwt,
                                 @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(AuthenticatedUser.from(jwt).id(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update any user, including role and the enabled flag")
    public UserResponse adminUpdate(@PathVariable UUID id,
                                    @AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody AdminUpdateUserRequest request) {
        return userService.adminUpdate(id, request, AuthenticatedUser.from(jwt));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a user")
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        userService.delete(id, AuthenticatedUser.from(jwt));
    }
}
