package com.kairos.user;

import com.kairos.auth.exception.EmailAlreadyExistsException;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.web.PageResponse;
import com.kairos.common.web.SortValidator;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.dto.AdminUpdateUserRequest;
import com.kairos.user.dto.CreateUserRequest;
import com.kairos.user.dto.UpdateProfileRequest;
import com.kairos.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** User management. Services return DTOs, mapped inside the transaction (open-in-view is disabled). */
@Service
@RequiredArgsConstructor
public class UserService {

    private static final Set<String> SORTABLE = Set.of("email", "fullName", "role", "createdAt");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper mapper;

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(String text, Pageable pageable) {
        Pageable safe = SortValidator.restrict(pageable, SORTABLE, Sort.by("fullName"));
        Page<User> page = (text == null || text.isBlank())
                ? users.findAll(safe)
                : users.search(text.trim(), safe);
        return PageResponse.from(page.map(mapper::toResponse));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyExistsException();
        }
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .role(request.role())
                .timeZone(request.timeZone() != null ? request.timeZone() : "UTC")
                .locale(request.locale() != null ? request.locale() : "uk")
                .build();
        try {
            return mapper.toResponse(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyExistsException();
        }
    }

    @Transactional
    public UserResponse updateProfile(UUID id, UpdateProfileRequest request) {
        User user = find(id);
        user.setFullName(request.fullName().trim());
        user.setTimeZone(request.timeZone());
        user.setLocale(request.locale());
        return mapper.toResponse(user);
    }

    @Transactional
    public UserResponse adminUpdate(UUID id, AdminUpdateUserRequest request, AuthenticatedUser actor) {
        User user = find(id);
        if (actor.id().equals(id) && (request.role() != user.getRole() || !request.enabled())) {
            throw new BadRequestException("Administrators cannot change their own role or disable themselves");
        }
        user.setFullName(request.fullName().trim());
        user.setTimeZone(request.timeZone());
        user.setLocale(request.locale());
        user.setRole(request.role());
        user.setEnabled(request.enabled());
        return mapper.toResponse(user);
    }

    @Transactional
    public void delete(UUID id, AuthenticatedUser actor) {
        if (actor.id().equals(id)) {
            throw new BadRequestException("Administrators cannot delete their own account");
        }
        User user = find(id);
        try {
            users.delete(user);
            users.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(
                    "The user is referenced by other data (e.g. organizes meetings); disable the account instead");
        }
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(UserNotFoundException::new);
    }
}
