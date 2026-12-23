package com.homesos247.user.shift.repository;

import com.homesos247.user.shift.entity.ShiftCheckin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShiftCheckinRepository extends JpaRepository<ShiftCheckin, UUID> {

    Optional<ShiftCheckin> findFirstByStaffProfileUserIdAndCheckedOutAtIsNullOrderByCheckedInAtDesc(UUID staffUserId);

    List<ShiftCheckin> findByRetentionExpiresAtBeforeAndSelfiePhotoUrlNot(Instant cutoff, String sentinel);
}
