package com.homesos247.user.config;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AdminPasswordInitializer implements ApplicationRunner {

    private static final String LOCKED_SENTINEL = "!LOCKED_INIT_REQUIRED!";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.security.initial-admin-password:}")
    private String initialAdminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        userRepository.findByRoleAndPasswordHash(Role.ADMIN, LOCKED_SENTINEL)
                .ifPresent(admin -> {
                    if (initialAdminPassword == null || initialAdminPassword.length() < 12) {
                        throw new IllegalStateException(
                                "INITIAL_ADMIN_PASSWORD must be configured (>= 12 chars) on first boot");
                    }
                    admin.setPasswordHash(passwordEncoder.encode(initialAdminPassword));
                    admin.setMustChangePassword(true);
                    userRepository.save(admin);
                });
    }
}
