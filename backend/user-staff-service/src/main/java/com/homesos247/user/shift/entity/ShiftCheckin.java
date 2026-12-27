package com.homesos247.user.shift.entity;

import com.homesos247.user.staff.entity.StaffProfile;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shift_checkins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShiftCheckin {

    public static final String PURGED_URL_SENTINEL = "PURGED_RETENTION_EXPIRED";
    public static final String PURGED_ANONYMIZED_SENTINEL = "PURGED_ANONYMIZED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_user_id", nullable = false)
    private StaffProfile staffProfile;

    @Column(name = "selfie_photo_url", nullable = false, columnDefinition = "text")
    private String selfiePhotoUrl;

    @Column(name = "checked_in_at", nullable = false, updatable = false)
    private Instant checkedInAt;

    @Column(name = "checked_out_at")
    private Instant checkedOutAt;

    @Column(name = "retention_expires_at", nullable = false)
    private Instant retentionExpiresAt;

    @PrePersist
    void onCreate() {
        if (checkedInAt == null) checkedInAt = Instant.now();
    }
}
