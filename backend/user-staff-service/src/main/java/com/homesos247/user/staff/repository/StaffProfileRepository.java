package com.homesos247.user.staff.repository;

import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.entity.StaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffProfileRepository extends JpaRepository<StaffProfile, UUID> {

    boolean existsByStaffCode(String staffCode);
    boolean existsByCccdHmac(String cccdHmac);

    @Query("select sp from StaffProfile sp join fetch sp.user where sp.userId = :userId")
    Optional<StaffProfile> findByIdWithUser(@Param("userId") UUID userId);

    @Query("select sp from StaffProfile sp join fetch sp.user order by sp.createdAt desc")
    List<StaffProfile> findAllWithUser();

    @Query("select sp from StaffProfile sp join fetch sp.user where sp.cccdStatus = :cccdStatus order by sp.createdAt desc")
    List<StaffProfile> findByCccdStatusWithUser(@Param("cccdStatus") CccdStatus cccdStatus);

    @Query("select sp from StaffProfile sp join fetch sp.user where sp.employmentStatus = :employmentStatus order by sp.createdAt desc")
    List<StaffProfile> findByEmploymentStatusWithUser(@Param("employmentStatus") EmploymentStatus employmentStatus);

    @Query("""
            select sp from StaffProfile sp join fetch sp.user
            where sp.cccdStatus = :cccdStatus and sp.employmentStatus = :employmentStatus
            order by sp.createdAt desc
            """)
    List<StaffProfile> findByCccdStatusAndEmploymentStatusWithUser(
            @Param("cccdStatus") CccdStatus cccdStatus,
            @Param("employmentStatus") EmploymentStatus employmentStatus);
}
