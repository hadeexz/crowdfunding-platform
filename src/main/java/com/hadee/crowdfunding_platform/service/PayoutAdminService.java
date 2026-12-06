package com.hadee.crowdfunding_platform.service;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.PayoutResponse;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.Role;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.exception.ForbiddenActionException;
import com.hadee.crowdfunding_platform.exception.ResourceNotFoundException;
import com.hadee.crowdfunding_platform.payment.PayoutGateway;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;
import com.hadee.crowdfunding_platform.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// NOT @Transactional on purpose: the gateway is called outside any database transaction.
// The database changes happen in PayoutStateService, each in its own small transaction.
@Service
@RequiredArgsConstructor
@Slf4j
public class PayoutAdminService {

    private final PayoutRepository payoutRepository;
    private final UserRepository userRepository;
    private final PayoutStateService payoutStateService;
    private final PayoutGateway payoutGateway;
    private final GiveLivesProperties props;

    public List<PayoutResponse> list(PayoutStatus status) {
        return payoutRepository.findByStatusOrderByCreatedAtAsc(status).stream()
                .map(this::toResponse)
                .toList();
    }

    public PayoutResponse approve(Long adminId, Long payoutId, String ipAddress) {
        loadForReview(adminId, payoutId);
        payoutStateService.approve(payoutId, adminId, ipAddress);
        return reload(payoutId);
    }

    public PayoutResponse reject(Long adminId, Long payoutId, String reason, String ipAddress) {
        loadForReview(adminId, payoutId);
        payoutStateService.reject(payoutId, adminId, reason.trim(), ipAddress);
        return reload(payoutId);
    }

    public PayoutResponse release(Long adminId, Long payoutId, String ipAddress) {
        Payout payout = loadForReview(adminId, payoutId);

        if (payout.getStatus() != PayoutStatus.APPROVED && payout.getStatus() != PayoutStatus.PENDING) {
            throw new ConflictException("Only an approved payout can be released. This one is "
                    + payout.getStatus());
        }
        if (!canBePaid(payout)) {
            throw new ConflictException("This payout cannot be paid: the creator is banned "
                    + "or the campaign is no longer successful");
        }

        String reference = payoutGateway.send(payout.getId(), payout.getPayoutAmount());

        boolean done = payoutStateService.markReleased(payoutId,
                List.of(PayoutStatus.PENDING, PayoutStatus.APPROVED), reference, adminId, ipAddress);
        if (!done) {
            throw new ConflictException("This payout was just changed by someone else. Please reload.");
        }
        return reload(payoutId);
    }

    // Called by the job. Pays small payouts that need no review. Returns how many were released.
    public int releasePendingPayouts() {
        List<Long> ids = payoutRepository.findIdsReadyForAutoRelease(
                PayoutStatus.PENDING, CampaignStatus.SUCCESSFUL,
                PageRequest.of(0, props.getJobBatchSize()));

        int released = 0;
        for (Long id : ids) {
            try {
                if (releaseAutomatically(id)) {
                    released++;
                }
            } catch (RuntimeException e) {
                log.error("Automatic release of payout {} failed", id, e);
            }
        }
        return released;
    }

    private boolean releaseAutomatically(Long payoutId) {
        Payout payout = payoutRepository.findWithDetailsById(payoutId).orElse(null);
        if (payout == null || payout.getStatus() != PayoutStatus.PENDING
                || payout.isRequiresReview() || !canBePaid(payout)) {
            return false;
        }
        String reference = payoutGateway.send(payout.getId(), payout.getPayoutAmount());
        boolean done = payoutStateService.markReleased(payoutId,
                List.of(PayoutStatus.PENDING), reference, null, null);
        if (done) {
            log.info("Payout {} released automatically: {} to creator {}, reference {}",
                    payoutId, payout.getPayoutAmount(), payout.getCreator().getId(), reference);
        }
        return done;
    }

    // The caller must be an admin, the payout must exist, and nobody reviews their own payout
    private Payout loadForReview(Long adminId, Long payoutId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenActionException("Only admins can manage payouts");
        }
        Payout payout = payoutRepository.findWithDetailsById(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found"));
        if (payout.getCreator().getId().equals(adminId)) {
            throw new ForbiddenActionException("You cannot review your own payout");
        }
        return payout;
    }

    private boolean canBePaid(Payout payout) {
        return !payout.getCreator().isBanned()
                && payout.getCampaign().getStatus() == CampaignStatus.SUCCESSFUL;
    }

    private PayoutResponse reload(Long payoutId) {
        return payoutRepository.findWithDetailsById(payoutId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found"));
    }

    private PayoutResponse toResponse(Payout p) {
        return new PayoutResponse(
                p.getId(),
                p.getCampaign().getId(),
                p.getCampaign().getTitle(),
                p.getCreator().getId(),
                p.getCreator().getFullName(),
                p.getGrossAmount(),
                p.getPlatformFee(),
                p.getPayoutAmount(),
                p.isRequiresReview(),
                p.getStatus(),
                p.getRemarks(),
                p.getReviewedAt(),
                p.getPayoutReference(),
                p.getReleasedAt(),
                p.getCreatedAt());
    }
}