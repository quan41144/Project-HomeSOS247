package com.homesos247.user.auth.repository;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByPhoneNumber(String phoneNumber);

    /**
     * Khóa dòng user khi đăng nhập/đăng ký để hai thiết bị đăng nhập đồng thời
     * được tuần tự hóa: chỉ thiết bị mới nhất giữ phiên ACTIVE, thiết bị trước bị đăng xuất.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.phoneNumber = :phoneNumber")
    Optional<User> findByPhoneNumberForUpdate(@Param("phoneNumber") String phoneNumber);
    Optional<User> findByRoleAndPasswordHash(Role role, String passwordHash);
    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    boolean existsByPhoneNumber(String phoneNumber);
    boolean existsByEmail(String email);
}
