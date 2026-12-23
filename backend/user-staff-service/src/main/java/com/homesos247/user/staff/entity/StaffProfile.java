package com.homesos247.user.staff.entity;

import com.homesos247.user.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "staff_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "staff_code", nullable = false, unique = true, length = 30)
    private String staffCode;

    @Column(name = "avatar_url", columnDefinition = "text")
    private String avatarUrl;

    @Column(name = "level", nullable = false, length = 30)
    private String level;

    @Column(name = "cccd_encrypted", nullable = false, columnDefinition = "text")
    private String cccdEncrypted;

    @Column(name = "cccd_hmac", nullable = false, unique = true, length = 128)
    private String cccdHmac;

    @Column(name = "cccd_masked", nullable = false, length = 30)
    private String cccdMasked;

    @Enumerated(EnumType.STRING)
    @Column(name = "cccd_status", nullable = false, length = 20)
    @Builder.Default
    private CccdStatus cccdStatus = CccdStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_status", nullable = false, length = 20)
    @Builder.Default
    private EmploymentStatus employmentStatus = EmploymentStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
