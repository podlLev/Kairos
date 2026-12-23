package com.kairos.user;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Creates the first administrator on startup if the system has none yet. */
@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(BootstrapAdminProperties.class)
public class AdminBootstrap implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final BootstrapAdminProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled() || users.existsByRole(Role.ADMIN)) {
            return;
        }
        users.save(User.builder()
                .email(properties.email().trim().toLowerCase(Locale.ROOT))
                .passwordHash(passwordEncoder.encode(properties.password()))
                .fullName(properties.fullName())
                .role(Role.ADMIN)
                .build());
        log.warn("Bootstrap administrator '{}' created. Change its password and set "
                + "app.bootstrap-admin.enabled=false in production.", properties.email());
    }
}
