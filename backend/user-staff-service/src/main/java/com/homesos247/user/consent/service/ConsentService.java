package com.homesos247.user.consent.service;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.user.consent.dto.ConsentDtos.*;

import java.util.List;
import java.util.UUID;

public interface ConsentService {
    ConsentResponse accept(UUID userId, AcceptConsentRequest req);
    int revoke(UUID userId, ConsentType consentType);
    List<ConsentResponse> listMyConsents(UUID userId, boolean activeOnly);
    ConsentStatusResponse checkStatus(UUID userId, ConsentType consentType);
    void requireActiveConsent(UUID userId, ConsentType consentType);
}
