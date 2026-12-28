package com.homesos247.user.shift.service.impl;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.util.TimeSlotUtils;
import com.homesos247.user.consent.service.ConsentService;
import com.homesos247.user.shift.dto.ShiftDtos.*;
import com.homesos247.user.shift.entity.ShiftCheckin;
import com.homesos247.user.shift.entity.ShiftStatus;
import com.homesos247.user.shift.entity.WorkShift;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.repository.WorkShiftRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import com.homesos247.user.shift.service.ShiftService;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.entity.StaffProfile;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShiftServiceImpl implements ShiftService {

    private static final Duration EARLY_CHECKIN_GRACE = Duration.ofMinutes(15);

    private final WorkShiftRepository workShiftRepository;
    private final ShiftCheckinRepository checkinRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final ConsentService consentService;
    private final SelfiePhotoStorage selfiePhotoStorage;

    @Value("${app.storage.selfie-retention-days:90}")
    private long selfieRetentionDays = 90;

    @Override
    @Transactional
    public List<WorkShiftResponse> registerShifts(UUID staffUserId, RegisterShiftsRequest req) {
        StaffProfile staff = requireEligibleStaff(staffUserId);
        Instant now = Instant.now();

        List<WorkShift> result = new ArrayList<>();
        for (ShiftRegistrationItem item : req.shifts()) {
            TimeSlotUtils.TimeWindow window = TimeSlotUtils.toUtcWindow(item.shiftDate(), item.shiftSlot());
            if (!window.end().isAfter(now)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Không thể đăng ký ca đã kết thúc: " + item.shiftDate() + " " + item.shiftSlot());
            }

            Optional<WorkShift> existingOpt = workShiftRepository
                    .findByStaffProfileUserIdAndShiftDateAndShiftSlot(
                            staffUserId, item.shiftDate(), item.shiftSlot());

            if (existingOpt.isPresent()) {
                WorkShift existing = existingOpt.get();
                if (existing.getStatus() == ShiftStatus.CANCELLED) {
                    existing.setStatus(ShiftStatus.SCHEDULED);
                    existing.setCheckin(null);
                    result.add(workShiftRepository.save(existing));
                } else {
                    result.add(existing); // idempotent nếu đã đăng ký
                }
            } else {
                WorkShift created = workShiftRepository.save(WorkShift.builder()
                        .staffProfile(staff)
                        .shiftDate(item.shiftDate())
                        .shiftSlot(item.shiftSlot())
                        .startAt(window.start())
                        .endAt(window.end())
                        .status(ShiftStatus.SCHEDULED)
                        .build());
                result.add(created);
            }
        }

        return result.stream()
                .sorted(Comparator.comparing(WorkShift::getStartAt))
                .map(this::toShiftResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkShiftResponse> listMyShifts(UUID staffUserId, LocalDate fromDate, LocalDate toDate) {
        LocalDate from = (fromDate != null) ? fromDate : LocalDate.now(TimeSlotUtils.VN_ZONE);
        LocalDate to = (toDate != null) ? toDate : from.plusDays(7);
        if (from.isAfter(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Khoảng ngày fromDate phải trước hoặc bằng toDate");
        }
        return workShiftRepository
                .findByStaffProfileUserIdAndShiftDateBetweenOrderByStartAtAsc(staffUserId, from, to)
                .stream()
                .map(this::toShiftResponse)
                .toList();
    }

    @Override
    @Transactional
    public void cancelShift(UUID staffUserId, UUID shiftId) {
        WorkShift shift = workShiftRepository.findByIdAndStaffProfileUserId(shiftId, staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca trực"));

        if (shift.getStatus() != ShiftStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chỉ được hủy ca ở trạng thái SCHEDULED");
        }
        shift.setStatus(ShiftStatus.CANCELLED);
        workShiftRepository.save(shift);
    }

    /**
     * Check-in Selfie 1 lần cho toàn bộ chuỗi ca liền kề (vd: EVENING 18:00-22:00 + NIGHT 22:00-06:00).
     * Bắt buộc đã có ConsentType.SELFIE (chứng cứ hậu kiểm, không AI nhận diện khuôn mặt).
     */
    @Override
    @Transactional
    public CheckinResponse checkInWithSelfie(UUID staffUserId, byte[] rawSelfieBytes, Instant now) {
        consentService.requireActiveConsent(staffUserId, ConsentType.SELFIE);
        StaffProfile staff = requireEligibleStaff(staffUserId);

        if (checkinRepository
                .findFirstByStaffProfileUserIdAndCheckedOutAtIsNullOrderByCheckedInAtDesc(staffUserId)
                .isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bạn đang trong một phiên check-in chưa kết thúc");
        }

        List<WorkShift> upcoming = workShiftRepository
                .findByStaffProfileUserIdAndStatusAndEndAtAfterOrderByStartAtAsc(
                        staffUserId, ShiftStatus.SCHEDULED, now);

        Instant earliestAllowedStart = now.plus(EARLY_CHECKIN_GRACE);
        int anchorIndex = -1;
        for (int i = 0; i < upcoming.size(); i++) {
            WorkShift s = upcoming.get(i);
            if (!s.getStartAt().isAfter(earliestAllowedStart) && s.getEndAt().isAfter(now)) {
                anchorIndex = i;
                break;
            }
        }
        if (anchorIndex == -1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Không có ca trực nào đến giờ check-in (chỉ mở trước tối đa 15 phút)");
        }

        // Gom toàn bộ chuỗi ca nối đuôi liên tiếp nhau (next.startAt == prev.endAt)
        List<WorkShift> contiguousChain = new ArrayList<>();
        contiguousChain.add(upcoming.get(anchorIndex));
        for (int i = anchorIndex + 1; i < upcoming.size(); i++) {
            WorkShift prev = contiguousChain.get(contiguousChain.size() - 1);
            WorkShift next = upcoming.get(i);
            if (next.getStartAt().equals(prev.getEndAt())) {
                contiguousChain.add(next);
            } else {
                break;
            }
        }

        String photoUrl = selfiePhotoStorage.saveSanitized(rawSelfieBytes);
        ShiftCheckin checkin = checkinRepository.save(ShiftCheckin.builder()
                .staffProfile(staff)
                .selfiePhotoUrl(photoUrl)
                .checkedInAt(now)
                .retentionExpiresAt(now.plus(Duration.ofDays(selfieRetentionDays)))
                .build());

        for (WorkShift shift : contiguousChain) {
            shift.setCheckin(checkin);
            shift.setStatus(ShiftStatus.CHECKED_IN);
        }
        workShiftRepository.saveAll(contiguousChain);

        return new CheckinResponse(
                checkin.getId(),
                checkin.getSelfiePhotoUrl(),
                checkin.getCheckedInAt(),
                checkin.getCheckedOutAt(),
                checkin.getRetentionExpiresAt(),
                contiguousChain.stream().map(this::toShiftResponse).toList()
        );
    }

    @Override
    @Transactional
    public CheckinResponse checkOut(UUID staffUserId, Instant now) {
        ShiftCheckin checkin = checkinRepository
                .findFirstByStaffProfileUserIdAndCheckedOutAtIsNullOrderByCheckedInAtDesc(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có phiên check-in đang mở"));

        checkin.setCheckedOutAt(now);
        checkinRepository.save(checkin);

        List<WorkShift> linked = workShiftRepository.findByCheckinIdOrderByStartAtAsc(checkin.getId());
        for (WorkShift s : linked) {
            if (s.getStatus() == ShiftStatus.CHECKED_IN) {
                if (s.getStartAt().isAfter(now)) {
                    // Ca sau trong chuỗi chưa bắt đầu -> trả về SCHEDULED để thợ có thể check-in lại sau
                    s.setCheckin(null);
                    s.setStatus(ShiftStatus.SCHEDULED);
                } else {
                    s.setStatus(ShiftStatus.COMPLETED);
                }
            }
        }
        workShiftRepository.saveAll(linked);

        return new CheckinResponse(
                checkin.getId(),
                checkin.getSelfiePhotoUrl(),
                checkin.getCheckedInAt(),
                checkin.getCheckedOutAt(),
                checkin.getRetentionExpiresAt(),
                linked.stream().map(this::toShiftResponse).toList()
        );
    }

    /** API nội bộ cho commerce-service kiểm tra thợ nào có chuỗi ca phủ trọn [start, end] (kể cả qua 00:00) */
    @Override
    @Transactional(readOnly = true)
    public CoveringStaffResponse findCoveringStaff(
            Instant start, Instant end, List<UUID> candidateStaffIds, boolean requireCheckedIn) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng thời gian start/end không hợp lệ");
        }

        Collection<ShiftStatus> statuses = requireCheckedIn
                ? List.of(ShiftStatus.CHECKED_IN)
                : List.of(ShiftStatus.SCHEDULED, ShiftStatus.CHECKED_IN);

        boolean filterByStaff = candidateStaffIds != null && !candidateStaffIds.isEmpty();
        Collection<UUID> idsParam = filterByStaff ? candidateStaffIds : List.of(new UUID(0L, 0L));

        List<WorkShift> overlaps = workShiftRepository.findEligibleOverlappingShifts(
                statuses, start, end, filterByStaff, idsParam);

        Map<UUID, List<TimeSlotUtils.TimeWindow>> byStaff = overlaps.stream()
                .collect(Collectors.groupingBy(
                        ws -> ws.getStaffProfile().getUserId(),
                        LinkedHashMap::new,
                        Collectors.mapping(
                                ws -> new TimeSlotUtils.TimeWindow(ws.getStartAt(), ws.getEndAt()),
                                Collectors.toList())
                ));

        List<UUID> coveringIds = byStaff.entrySet().stream()
                .filter(e -> TimeSlotUtils.isCoveredByShiftChain(e.getValue(), start, end))
                .map(Map.Entry::getKey)
                .toList();

        return new CoveringStaffResponse(start, end, requireCheckedIn, coveringIds);
    }

    private StaffProfile requireEligibleStaff(UUID staffUserId) {
        StaffProfile staff = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        if (!staff.getUser().isActive() || staff.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản thợ đang bị khóa hoặc ngừng hoạt động");
        }
        if (staff.getCccdStatus() != CccdStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Hồ sơ CCCD chưa được duyệt");
        }
        return staff;
    }

    private WorkShiftResponse toShiftResponse(WorkShift s) {
        return new WorkShiftResponse(
                s.getId(), s.getShiftDate(), s.getShiftSlot(),
                s.getStartAt(), s.getEndAt(), s.getStatus(),
                s.getCheckin() != null ? s.getCheckin().getId() : null);
    }
}
