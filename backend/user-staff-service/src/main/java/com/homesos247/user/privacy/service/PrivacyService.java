package com.homesos247.user.privacy.service;

import com.homesos247.user.privacy.dto.PrivacyDtos.*;

import java.util.UUID;

public interface PrivacyService {
    AnonymizeResultResponse deleteMyCustomerAccount(UUID currentUserId, DeleteMyAccountRequest req);
    AnonymizeResultResponse anonymizeUserByAdmin(UUID adminUserId, UUID targetUserId, AdminAnonymizeRequest req);
}
