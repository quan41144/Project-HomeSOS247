package com.homesos247.user.shift;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.enums.Role;
import com.homesos247.common.enums.ShiftSlot;
import com.homesos247.common.util.TimeSlotUtils;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.consent.service.ConsentService;
import com.homesos247.user.shift.dto.ShiftDtos.*;
import com.homesos247.user.shift.entity.ShiftCheckin;
import com.homesos247.user.shift.entity.ShiftStatus;
import com.homesos247.user.shift.entity.WorkShift;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.repository.WorkShiftRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import com.homesos247.user.shift.service.ShiftService;
import com.homesos247.user.shift.service.impl.ShiftServiceImpl;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.entity.StaffProfile;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShiftOvernightAndChainTest {

    @Mock private WorkShiftRepository workShiftRepository;
    @Mock private ShiftCheckinRepository checkinRepository;
    @Mock private StaffProfileRepository staffProfileRepository;
    @Mock private ConsentService consentService;
    @Mock private SelfiePhotoStorage selfiePhotoStorage;

    private ShiftService shiftService;
    private StaffProfile staff;

    @BeforeEach
    void setup() {
        shiftService = new ShiftServiceImpl(
                workShiftRepository, checkinRepository, staffProfileRepository,
                consentService, selfiePhotoStorage);

        UUID staffId = UUID.randomUUID();
        User u = User.builder().id(staffId).phoneNumber("0988888888").fullName("Thợ A")
                .role(Role.STAFF).active(true).build();
        staff = StaffProfile.builder().userId(staffId).user(u).staffCode("STF-01").level("SENIOR")
                .cccdStatus(CccdStatus.APPROVED).employmentStatus(EmploymentStatus.ACTIVE).build();
    }

    @Test
    void nightShift_crossesMidnightInVietnamTimezoneToCorrectUtcWindow() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        TimeSlotUtils.TimeWindow night = TimeSlotUtils.toUtcWindow(date, ShiftSlot.NIGHT);

        // 22:00 23/12 VN -> 15:00Z 23/12; 06:00 24/12 VN -> 23:00Z 23/12
        assertThat(night.start()).isEqualTo(Instant.parse("2026-12-23T15:00:00Z"));
        assertThat(night.end()).isEqualTo(Instant.parse("2026-12-23T23:00:00Z"));
    }

    @Test
    void singleSelfieCheckin_linksContiguousEveningAndNightChain_andStopsAtGap() {
        LocalDate d1 = LocalDate.of(2026, 12, 23);
        LocalDate d2 = LocalDate.of(2026, 12, 24);
        var eveningWin = TimeSlotUtils.toUtcWindow(d1, ShiftSlot.EVENING);     // 18:00-22:00 VN
        var nightWin = TimeSlotUtils.toUtcWindow(d1, ShiftSlot.NIGHT);         // 22:00-06:00 VN
        var afternoonNext = TimeSlotUtils.toUtcWindow(d2, ShiftSlot.AFTERNOON); // 14:00-18:00 VN (có khoảng trống)

        WorkShift s1 = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d1).shiftSlot(ShiftSlot.EVENING)
                .startAt(eveningWin.start()).endAt(eveningWin.end()).status(ShiftStatus.SCHEDULED).build();
        WorkShift s2 = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d1).shiftSlot(ShiftSlot.NIGHT)
                .startAt(nightWin.start()).endAt(nightWin.end()).status(ShiftStatus.SCHEDULED).build();
        WorkShift s3 = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d2).shiftSlot(ShiftSlot.AFTERNOON)
                .startAt(afternoonNext.start()).endAt(afternoonNext.end()).status(ShiftStatus.SCHEDULED).build();

        // Check-in lúc 17:50 VN (trước ca EVENING 10 phút)
        Instant checkinTime = ZonedDateTime.of(d1, LocalTime.of(17, 50), TimeSlotUtils.VN_ZONE).toInstant();

        when(staffProfileRepository.findByIdWithUser(staff.getUserId())).thenReturn(Optional.of(staff));
        when(checkinRepository.findFirstByStaffProfileUserIdAndCheckedOutAtIsNullOrderByCheckedInAtDesc(staff.getUserId()))
                .thenReturn(Optional.empty());
        when(workShiftRepository.findByStaffProfileUserIdAndStatusAndEndAtAfterOrderByStartAtAsc(
                staff.getUserId(), ShiftStatus.SCHEDULED, checkinTime))
                .thenReturn(List.of(s1, s2, s3));
        when(selfiePhotoStorage.saveSanitized(any())).thenReturn("/uploads/checkins/mock.jpg");
        when(checkinRepository.save(any())).thenAnswer(inv -> {
            ShiftCheckin c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        CheckinResponse resp = shiftService.checkInWithSelfie(staff.getUserId(), new byte[]{1, 2, 3}, checkinTime);

        verify(consentService).requireActiveConsent(staff.getUserId(), ConsentType.SELFIE);
        assertThat(resp.linkedShifts()).hasSize(2);
        assertThat(s1.getStatus()).isEqualTo(ShiftStatus.CHECKED_IN);
        assertThat(s2.getStatus()).isEqualTo(ShiftStatus.CHECKED_IN);
        assertThat(s2.getCheckin().getId()).isEqualTo(s1.getCheckin().getId());
        assertThat(s3.getStatus()).isEqualTo(ShiftStatus.SCHEDULED);
        assertThat(s3.getCheckin()).isNull();
    }

    @Test
    void listMyShifts_returnsShiftsWithinRequestedRange() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        LocalDate d = LocalDate.of(2026, 12, 10);
        var nightWin = TimeSlotUtils.toUtcWindow(d, ShiftSlot.NIGHT);
        WorkShift night = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d).shiftSlot(ShiftSlot.NIGHT)
                .startAt(nightWin.start()).endAt(nightWin.end()).status(ShiftStatus.COMPLETED).build();
        when(workShiftRepository.findByStaffProfileUserIdAndShiftDateBetweenOrderByStartAtAsc(
                staff.getUserId(), from, to)).thenReturn(List.of(night));

        List<WorkShiftResponse> res = shiftService.listMyShifts(staff.getUserId(), from, to);

        assertThat(res).hasSize(1);
        assertThat(res.get(0).id()).isEqualTo(night.getId());
        assertThat(res.get(0).shiftSlot()).isEqualTo(ShiftSlot.NIGHT);
        assertThat(res.get(0).status()).isEqualTo(ShiftStatus.COMPLETED);
        assertThat(res.get(0).startAt()).isEqualTo(nightWin.start());
        assertThat(res.get(0).endAt()).isEqualTo(nightWin.end());
        assertThat(res.get(0).checkinId()).isNull();
    }

    @Test
    void listMyShifts_fromAfterTo_throwsBadRequest() {
        LocalDate from = LocalDate.of(2026, 12, 31);
        LocalDate to = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> shiftService.listMyShifts(staff.getUserId(), from, to))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(workShiftRepository);
    }

    @Test
    void findCoveringStaff_coversOvernightWindowAcrossEveningAndNight() {
        LocalDate d1 = LocalDate.of(2026, 12, 23);
        var eveningWin = TimeSlotUtils.toUtcWindow(d1, ShiftSlot.EVENING);
        var nightWin = TimeSlotUtils.toUtcWindow(d1, ShiftSlot.NIGHT);

        WorkShift s1 = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d1).shiftSlot(ShiftSlot.EVENING)
                .startAt(eveningWin.start()).endAt(eveningWin.end()).status(ShiftStatus.CHECKED_IN).build();
        WorkShift s2 = WorkShift.builder().id(UUID.randomUUID()).staffProfile(staff)
                .shiftDate(d1).shiftSlot(ShiftSlot.NIGHT)
                .startAt(nightWin.start()).endAt(nightWin.end()).status(ShiftStatus.CHECKED_IN).build();

        // Đơn sửa chữa từ 21:30 23/12 đến 00:30 24/12 VN (vắt qua 22:00 và qua 00:00)
        Instant orderStart = ZonedDateTime.of(d1, LocalTime.of(21, 30), TimeSlotUtils.VN_ZONE).toInstant();
        Instant orderEnd = ZonedDateTime.of(d1.plusDays(1), LocalTime.of(0, 30), TimeSlotUtils.VN_ZONE).toInstant();

        when(workShiftRepository.findEligibleOverlappingShifts(
                eq(List.of(ShiftStatus.CHECKED_IN)), eq(orderStart), eq(orderEnd), eq(false), anyCollection()))
                .thenReturn(List.of(s1, s2));

        CoveringStaffResponse res = shiftService.findCoveringStaff(orderStart, orderEnd, null, true);

        assertThat(res.staffIds()).containsExactly(staff.getUserId());
    }
}
