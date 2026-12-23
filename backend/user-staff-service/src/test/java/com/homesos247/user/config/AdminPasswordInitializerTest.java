package com.homesos247.user.config;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminPasswordInitializerTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void initializesLockedAdminPasswordAndForcesChange() {
        User admin = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0900000000")
                .passwordHash("!LOCKED_INIT_REQUIRED!")
                .fullName("System Administrator")
                .role(Role.ADMIN)
                .mustChangePassword(false)
                .build();
        when(userRepository.findByRoleAndPasswordHash(Role.ADMIN, "!LOCKED_INIT_REQUIRED!"))
                .thenReturn(Optional.of(admin));

        AdminPasswordInitializer initializer = new AdminPasswordInitializer(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "initialAdminPassword", "AdminInit@2026!");

        initializer.run(new DefaultApplicationArguments());

        assertTrue(admin.isMustChangePassword());
        assertNotEquals("!LOCKED_INIT_REQUIRED!", admin.getPasswordHash());
        assertTrue(passwordEncoder.matches("AdminInit@2026!", admin.getPasswordHash()));
        verify(userRepository).save(admin);
    }

    @Test
    void throwsWhenInitialAdminPasswordIsTooShort() {
        User admin = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0900000000")
                .passwordHash("!LOCKED_INIT_REQUIRED!")
                .role(Role.ADMIN)
                .build();
        when(userRepository.findByRoleAndPasswordHash(Role.ADMIN, "!LOCKED_INIT_REQUIRED!"))
                .thenReturn(Optional.of(admin));

        AdminPasswordInitializer initializer = new AdminPasswordInitializer(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "initialAdminPassword", "short");

        assertThrows(IllegalStateException.class,
                () -> initializer.run(new DefaultApplicationArguments()));
        verify(userRepository, never()).save(any());
    }
}
