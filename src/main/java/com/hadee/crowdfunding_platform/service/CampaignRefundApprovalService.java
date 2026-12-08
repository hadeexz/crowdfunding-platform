package com.hadee.crowdfunding_platform.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.RefundApprovalResponse;
import com.hadee.crowdfunding_platform.dto.SuspendedCampaignResponse;
import com.hadee.crowdfunding_platform.entity.AdminAction;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.Role;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.exception.ForbiddenActionException;
import com.hadee.crowdfunding_platform.exception.ResourceNotFoundException;
import com.hadee.crowdfunding_platform.repository.AdminActionRepository;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;
import com.hadee.crowdfunding_platform.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// No class-level @Transactional: approveRefund and listSuspended have their own, and
// finishApprovedCampaigns must run without one (each campaign is finished in its own transaction).
@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignRefundApprovalService {

    private static final List<PaymentStatus> REFUND_STARTED =
            List.of(PaymentStatus.REFUND_INITIATED, PaymentStatus.REFUNDED);

    private final CampaignRepository campaignRepository;
    private final UserRepository userRepository;
    private final PayoutRepository payoutRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final AdminActionRepository adminActionRepository;
    private final SuspendedRefundCloser suspendedRefundCloser;
    private final GiveLivesProperties props;

    @Transactional(readOnly = true)
    public List<SuspendedCampaignResponse> listSuspended() {
        return campaignRepository.findByStatusOrderBySuspendedAtAsc(CampaignStatus.SUSPENDED).stream()
                .map(c -> new SuspendedCampaignResponse(
                        c.getId(), c.getTitle(), c.getCreator().getId(), c.getCreator().getFullName(),
                        c.getCurrentAmount(), c.getSuspensionReason(), c.getSuspendedAt()))
                .toList();
    }

    @Transactional
    public RefundApprovalResponse approveRefund(Long adminId, Long campaignId,
                                                String reason, String ipAddress) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenActionException("Only admins can approve refunds");
        }

        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found"));
        if (campaign.getStatus() != CampaignStatus.SUSPENDED) {
            throw new ConflictException("Only a suspended campaign can be refunded this way");
        }
        if (adminActionRepository.existsByTargetTypeAndTargetIdAndActionType(
                AdminTargetType.CAMPAIGN, campaignId, AdminActionType.APPROVE_CAMPAIGN_REFUND)) {
            throw new ConflictException("The refund of this campaign is already approved");
        }

        // The creator can never be paid for a campaign that is being refunded
        Payout payout = payoutRepository.findByCampaignId(campaignId).orElse(null);
        if (payout != null && payout.getStatus() == PayoutStatus.RELEASED) {
            throw new ConflictException("The payout of this campaign has already been released");
        }

        // 1. All counted payments become "refund owed" (net amount: the 10% fee stays with us)
        int marked = paymentTransactionRepository.markCampaignPaymentsForRefund(
                campaignId, PaymentStatus.SUCCESS, PaymentStatus.REFUND_INITIATED);
        if (marked == 0 && !paymentTransactionRepository
                .existsByDonationCampaignIdAndStatusIn(campaignId, REFUND_STARTED)) {
            throw new ConflictException("This campaign has no payments to refund");
        }

        // 2. Its payout (if any) is cancelled
        if (payout != null) {
            int rejected = payoutRepository.markRejected(payout.getId(),
                    List.of(PayoutStatus.PENDING, PayoutStatus.UNDER_REVIEW, PayoutStatus.APPROVED),
                    PayoutStatus.REJECTED, admin, LocalDateTime.now(ZoneOffset.UTC),
                    "Campaign refunded to donors after suspension");
            if (rejected == 0) {
                // Somebody changed the payout at the same moment: undo everything and try again
                throw new ConflictException("The payout changed while approving. Please try again");
            }
        }

        // 3. Permanent record
        AdminAction action = new AdminAction();
        action.setAdmin(admin);
        action.setActionType(AdminActionType.APPROVE_CAMPAIGN_REFUND);
        action.setTargetType(AdminTargetType.CAMPAIGN);
        action.setTargetId(campaignId);
        action.setReason(reason.trim());
        action.setIpAddress(ipAddress);
        adminActionRepository.save(action);

        log.warn("Refund of campaign {} approved by admin {}: {} payment(s) queued", campaignId, adminId, marked);
        return new RefundApprovalResponse(campaignId, marked,
                "Refunds queued. Donors get their money back minus the 10% service fee. "
                        + "The campaign becomes REFUNDED when every refund is done.");
    }

    // Called by the job. Moves fully refunded campaigns to REFUNDED. Returns how many were finished.
    public int finishApprovedCampaigns() {
        List<Long> ids = campaignRepository.findIdsReadyForSuspendedRefundClose(
                CampaignStatus.SUSPENDED, AdminTargetType.CAMPAIGN,
                AdminActionType.APPROVE_CAMPAIGN_REFUND, DonationStatus.REFUNDED,
                CampaignRefundCloser.OPEN_PAYMENT_STATUSES,
                PageRequest.of(0, props.getJobBatchSize()));

        int finished = 0;
        for (Long id : ids) {
            try {
                if (suspendedRefundCloser.markRefundedIfDone(id)) {
                    finished++;
                    log.info("Campaign {} is fully refunded", id);
                }
            } catch (RuntimeException e) {
                log.error("Could not finish the refund of campaign {}", id, e);
            }
        }
        return finished;
    }
}