package com.homesos247.user.consent.service.impl;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.consent.dto.ConsentDtos.*;
import com.homesos247.user.consent.entity.UserConsent;
import com.homesos247.user.consent.repository.UserConsentRepository;
import com.homesos247.user.consent.service.ConsentService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConsentServiceImpl implements ConsentService {

    private final UserConsentRepository consentRepository;
    private final UserRepository userRepository;

    @Value("${app.consent.allowed-policy-versions:v2026.01}")
    private String allowedPolicyVersionsRaw = "v2026.01";

    @Override
    @Transactional
    public ConsentResponse accept(UUID userId, AcceptConsentRequest req) {
        String policyVersion = req.policyVersion().trim();
        if (!isAllowedPolicyVersion(policyVersion)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Phiên bản chính sách không hợp lệ; vui lòng tải lại ứng dụng để dùng phiên bản hiện hành");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));

        // Nếu đang active đúng phiên bản này rồi -> trả về idempotent, không tạo dòng rác
        List<UserConsent> activeList = consentRepository
                .findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, req.consentType());

        for (UserConsent existing : activeList) {
            if (existing.getPolicyVersion().equals(policyVersion)) {
                return toResponse(existing);
            }
        }

        // Nếu nâng lên policy_version mới -> đóng bản cũ (giữ nguyên bằng chứng accepted_at)
        Instant now = Instant.now();
        if (!activeList.isEmpty()) {
            activeList.forEach(c -> c.setRevokedAt(now));
            consentRepository.saveAll(activeList);
        }

        UserConsent saved = consentRepository.save(UserConsent.builder()
                .user(user)
                .consentType(req.consentType())
                .policyVersion(policyVersion)
                .acceptedAt(now)
                .build());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public int revoke(UUID userId, ConsentType consentType) {
        List<UserConsent> activeList = consentRepository
                .findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, consentType);
        if (activeList.isEmpty()) {
            return 0;
        }
        Instant now = Instant.now();
        activeList.forEach(c -> c.setRevokedAt(now));
        consentRepository.saveAll(activeList);
        return activeList.size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsentResponse> listMyConsents(UUID userId, boolean activeOnly) {
        List<UserConsent> list = activeOnly
                ? consentRepository.findByUserIdAndRevokedAtIsNullOrderByAcceptedAtDesc(userId)
                : consentRepository.findByUserIdOrderByAcceptedAtDesc(userId);
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ConsentStatusResponse checkStatus(UUID userId, ConsentType consentType) {
        return consentRepository
                .findFirstByUserIdAndConsentTypeAndRevokedAtIsNullOrderByAcceptedAtDesc(userId, consentType)
                .map(c -> new ConsentStatusResponse(userId, consentType, true, c.getPolicyVersion(), c.getAcceptedAt()))
                .orElseGet(() -> new ConsentStatusResponse(userId, consentType, false, null, null));
    }

    /** Dùng nội bộ trong user-staff-service (vd: bắt buộc trước khi Check-in Selfie hoặc nộp CCCD) */
    @Override
    @Transactional(readOnly = true)
    public void requireActiveConsent(UUID userId, ConsentType consentType) {
        if (!consentRepository.existsByUserIdAndConsentTypeAndRevokedAtIsNull(userId, consentType)) {
            throw new ResponseStatusException(
                    HttpStatus.PRECONDITION_REQUIRED,
                    "Cần xác nhận đồng ý xử lý dữ liệu (" + consentType + ") trước khi tiếp tục");
        }
    }

    private boolean isAllowedPolicyVersion(String policyVersion) {
        if (allowedPolicyVersionsRaw == null || allowedPolicyVersionsRaw.isBlank()) {
            return false;
        }
        for (String allowed : allowedPolicyVersionsRaw.split(",")) {
            if (allowed.trim().equals(policyVersion)) {
                return true;
            }
        }
        return false;
    }

    private ConsentResponse toResponse(UserConsent c) {
        return new ConsentResponse(
                c.getId(), c.getConsentType(), c.getPolicyVersion(),
                c.getAcceptedAt(), c.getRevokedAt(), c.isActive());
    }
}
