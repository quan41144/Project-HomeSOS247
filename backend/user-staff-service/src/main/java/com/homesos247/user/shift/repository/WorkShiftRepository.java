package com.homesos247.user.shift.repository;

import com.homesos247.common.enums.ShiftSlot;
import com.homesos247.user.shift.entity.ShiftStatus;
import com.homesos247.user.shift.entity.WorkShift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkShiftRepository extends JpaRepository<WorkShift, UUID> {

    Optional<WorkShift> findByStaffProfileUserIdAndShiftDateAndShiftSlot(
            UUID staffUserId, LocalDate shiftDate, ShiftSlot shiftSlot);

    Optional<WorkShift> findByIdAndStaffProfileUserId(UUID id, UUID staffUserId);

    List<WorkShift> findByStaffProfileUserIdAndShiftDateBetweenOrderByStartAtAsc(
            UUID staffUserId, LocalDate fromDate, LocalDate toDate);

    List<WorkShift> findByStaffProfileUserIdAndStatusAndEndAtAfterOrderByStartAtAsc(
            UUID staffUserId, ShiftStatus status, Instant now);

    List<WorkShift> findByCheckinIdOrderByStartAtAsc(UUID checkinId);

    @Query("""
            select ws from WorkShift ws
            join fetch ws.staffProfile sp
            join fetch sp.user u
            where ws.status in :statuses
              and ws.startAt < :windowEnd
              and ws.endAt > :windowStart
              and u.active = true
              and sp.cccdStatus = com.homesos247.user.staff.entity.CccdStatus.APPROVED
              and sp.employmentStatus = com.homesos247.user.staff.entity.EmploymentStatus.ACTIVE
              and (:filterByStaff = false or sp.userId in :staffIds)
            order by sp.userId asc, ws.startAt asc
            """)
    List<WorkShift> findEligibleOverlappingShifts(
            @Param("statuses") Collection<ShiftStatus> statuses,
            @Param("windowStart") Instant windowStart,
            @Param("windowEnd") Instant windowEnd,
            @Param("filterByStaff") boolean filterByStaff,
            @Param("staffIds") Collection<UUID> staffIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update WorkShift ws
            set ws.status = com.homesos247.user.shift.entity.ShiftStatus.CANCELLED
            where ws.staffProfile.userId = :staffUserId
              and ws.status = com.homesos247.user.shift.entity.ShiftStatus.SCHEDULED
            """)
    int cancelAllScheduledByStaffUserId(@Param("staffUserId") UUID staffUserId);
}
