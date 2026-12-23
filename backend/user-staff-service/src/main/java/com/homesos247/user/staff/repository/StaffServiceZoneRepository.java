package com.homesos247.user.staff.repository;

import com.homesos247.user.staff.entity.StaffServiceZone;
import com.homesos247.user.staff.entity.StaffServiceZoneId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface StaffServiceZoneRepository extends JpaRepository<StaffServiceZone, StaffServiceZoneId> {

    @Query("select ssz from StaffServiceZone ssz join fetch ssz.zone where ssz.id.staffUserId = :staffUserId")
    List<StaffServiceZone> findByStaffUserIdWithZone(@Param("staffUserId") UUID staffUserId);

    void deleteByIdStaffUserId(UUID staffUserId);
}
