package com.hadee.crowdfunding_platform.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.AdminAction;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.repository.AdminActionRepository;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;
import com.hadee.crowdfunding_platform.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PayoutStateService {

    private final PayoutRepository payoutRepository;
    private final UserRepository userRepository;
    private final AdminActionRepository adminActionRepository;

    @Transactional
    public void approve(Long payoutId, Long adminId, String ipAddress) {
        User admin = userRepository.getReferenceById(adminId);
        int changed = payoutRepository.markReviewed(payoutId,
                PayoutStatus.UNDER_REVIEW, PayoutStatus.APPROVED, admin, now());
        if (changed == 0) {
            throw new ConflictException("Only a payout that is under review can be approved");
        }
        audit(admin, AdminActionType.APPROVE_PAYOUT, payoutId, null, ipAddress);
    }

    @Transactional
    public void reject(Long payoutId, Long adminId, String reason, String ipAddress) {
        User admin = userRepository.getReferenceById(adminId);
        int changed = payoutRepository.markRejected(payoutId,
                List.of(PayoutStatus.PENDING, PayoutStatus.UNDER_REVIEW, PayoutStatus.APPROVED),
                PayoutStatus.REJECTED, admin, now(), reason);
        if (changed == 0) {
            throw new ConflictException("This payout can no longer be rejected");
        }
        audit(admin, AdminActionType.REJECT_PAYOUT, payoutId, reason, ipAddress);
    }

    // adminId is null for the automatic release of small payouts (no audit row: nobody to blame).
    // Returns false if somebody else changed the payout first.
    @Transactional
    public boolean markReleased(Long payoutId, Collection<PayoutStatus> allowedFrom,
                                String reference, Long adminId, String ipAddress) {
        int changed = payoutRepository.markReleased(payoutId, allowedFrom,
                PayoutStatus.RELEASED, reference, now());
        if (changed == 0) {
            return false;
        }
        if (adminId != null) {
            audit(userRepository.getReferenceById(adminId), AdminActionType.RELEASE_PAYOUT,
                    payoutId, null, ipAddress);
        }
        return true;
    }

    private void audit(User admin, AdminActionType type, Long payoutId, String reason, String ip) {
        AdminAction action = new AdminAction();
        action.setAdmin(admin);
        action.setActionType(type);
        action.setTargetType(AdminTargetType.PAYOUT);
        action.setTargetId(payoutId);
        action.setReason(reason);
        action.setIpAddress(ip);
        adminActionRepository.save(action);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}