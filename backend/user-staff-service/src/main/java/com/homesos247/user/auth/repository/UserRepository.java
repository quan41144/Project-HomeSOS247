package com.homesos247.user.auth.repository;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByPhoneNumber(String phoneNumber);
    Optional<User> findByRoleAndPasswordHash(Role role, String passwordHash);
    boolean existsByPhoneNumber(String phoneNumber);
    boolean existsByEmail(String email);
}
