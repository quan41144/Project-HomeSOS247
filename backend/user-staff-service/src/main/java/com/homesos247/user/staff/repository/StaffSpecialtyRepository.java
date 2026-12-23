package com.homesos247.user.staff.repository;

import com.homesos247.user.staff.entity.StaffSpecialty;
import com.homesos247.user.staff.entity.StaffSpecialtyId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StaffSpecialtyRepository extends JpaRepository<StaffSpecialty, StaffSpecialtyId> {
    List<StaffSpecialty> findByIdStaffUserId(UUID staffUserId);
    void deleteByIdStaffUserId(UUID staffUserId);
}
