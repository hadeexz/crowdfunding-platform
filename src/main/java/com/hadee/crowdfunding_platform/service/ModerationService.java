package com.hadee.crowdfunding_platform.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.dto.CampaignModerationResponse;
import com.hadee.crowdfunding_platform.dto.UserModerationResponse;
import com.hadee.crowdfunding_platform.entity.AdminAction;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class ModerationService {

    // Campaigns an admin can stop. DRAFT has no money; FAILED/REFUNDED are already being settled.
    private static final List<CampaignStatus> SUSPENDABLE =
            List.of(CampaignStatus.ACTIVE, CampaignStatus.GOAL_REACHED, CampaignStatus.SUCCESSFUL);

    // Once a refund has started there is no way back
    private static final List<PaymentStatus> REFUND_STARTED =
            List.of(PaymentStatus.REFUND_INITIATED, PaymentStatus.REFUNDED);

    private final CampaignRepository campaignRepository;
    private final UserRepository userRepository;
    private final PayoutRepository payoutRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final AdminActionRepository adminActionRepository;

    // ---------------------------------------------------------------- campaigns

    @Transactional
    public CampaignModerationResponse suspendCampaign(Long adminId, Long campaignId,
                                                      String reason, String ipAddress) {
        User admin = requireAdmin(adminId);
        Campaign campaign = campaignRepository.findByIdWithCreator(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found"));

        String problem = whyNotSuspendable(campaign);
        if (problem != null) {
            throw new ConflictException(problem);
        }
        applySuspension(campaign, admin, reason.trim(), ipAddress);
        return toResponse(campaign);
    }

    @Transactional
    public CampaignModerationResponse unsuspendCampaign(Long adminId, Long campaignId, String ipAddress) {
        User admin = requireAdmin(adminId);
        Campaign campaign = campaignRepository.findByIdWithCreator(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found"));

        if (campaign.getStatus() != CampaignStatus.SUSPENDED) {
            throw new ConflictException("Only a suspended campaign can be unsuspended");
        }
        if (campaign.getCreator().isBanned()) {
            throw new ConflictException("The creator is banned. Unban the creator first");
        }
        if (paymentTransactionRepository.existsByDonationCampaignIdAndStatusIn(campaignId, REFUND_STARTED)) {
            throw new ConflictException("Refunds for this campaign have already started");
        }

        // Pick the status that matches the money and the deadline
        boolean goalMet = campaign.getCurrentAmount().compareTo(campaign.getGoalAmount()) >= 0;
        boolean ended = !campaign.getDeadline().isAfter(LocalDateTime.now(ZoneOffset.UTC));
        CampaignStatus target;
        if (ended) {
            target = goalMet ? CampaignStatus.SUCCESSFUL : CampaignStatus.FAILED;
        } else {
            target = goalMet ? CampaignStatus.GOAL_REACHED : CampaignStatus.ACTIVE;
        }

        campaign.setStatus(target);
        campaign.setSuspendedBy(null);
        campaign.setSuspendedAt(null);
        campaign.setSuspensionReason(null);

        audit(admin, AdminActionType.UNSUSPEND_CAMPAIGN, AdminTargetType.CAMPAIGN,
                campaignId, null, ipAddress);
        return toResponse(campaign);
    }

    // -------------------------------------------------------------------- users

    @Transactional
    public UserModerationResponse banUser(Long adminId, Long userId, String reason, String ipAddress) {
        User admin = requireAdmin(adminId);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (target.getRole() == Role.ADMIN) {
            throw new ForbiddenActionException("Admins cannot be banned");
        }
        if (target.isBanned()) {
            throw new ConflictException("This user is already banned");
        }

        String cleanReason = reason.trim();
        target.setBanned(true);
        target.setBanReason(cleanReason);
        userRepository.save(target);
        audit(admin, AdminActionType.BAN_USER, AdminTargetType.USER, userId, cleanReason, ipAddress);

        // Stop all their running campaigns right now (same transaction)
        int suspended = 0;
        int skipped = 0;
        for (Campaign campaign : campaignRepository.findByCreatorId(userId)) {
            if (!SUSPENDABLE.contains(campaign.getStatus())) {
                continue;
            }
            if (whyNotSuspendable(campaign) != null) {
                skipped++;
                continue;
            }
            applySuspension(campaign, admin, limit("Creator banned: " + cleanReason), ipAddress);
            suspended++;
        }
        log.warn("User {} banned by admin {}: {} campaign(s) suspended, {} skipped",
                userId, adminId, suspended, skipped);
        return new UserModerationResponse(target.getId(), target.getFullName(),
                true, cleanReason, suspended, skipped);
    }

    @Transactional
    public UserModerationResponse unbanUser(Long adminId, Long userId, String ipAddress) {
        User admin = requireAdmin(adminId);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!target.isBanned()) {
            throw new ConflictException("This user is not banned");
        }
        target.setBanned(false);
        target.setBanReason(null);
        userRepository.save(target);
        audit(admin, AdminActionType.UNBAN_USER, AdminTargetType.USER, userId, null, ipAddress);

        // Campaigns stay suspended: an admin reviews each one on purpose
        return new UserModerationResponse(target.getId(), target.getFullName(), false, null, 0, 0);
    }

    // ------------------------------------------------------------------ helpers

    private User requireAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));
        if (admin.getRole() != Role.ADMIN) {
            throw new ForbiddenActionException("Only admins can do this");
        }
        return admin;
    }

    // Returns null when the campaign can be suspended, otherwise the reason it cannot
    private String whyNotSuspendable(Campaign campaign) {
        CampaignStatus status = campaign.getStatus();
        if (!SUSPENDABLE.contains(status)) {
            return "A campaign that is " + status + " cannot be suspended";
        }
        if (status == CampaignStatus.SUCCESSFUL
                && payoutRepository.findByCampaignId(campaign.getId())
                        .filter(p -> p.getStatus() == PayoutStatus.RELEASED).isPresent()) {
            return "The payout of this campaign has already been released, so it cannot be suspended";
        }
        return null;
    }

    private void applySuspension(Campaign campaign, User admin, String reason, String ipAddress) {
        campaign.setStatus(CampaignStatus.SUSPENDED);
        campaign.setSuspendedBy(admin);
        campaign.setSuspendedAt(LocalDateTime.now(ZoneOffset.UTC));
        campaign.setSuspensionReason(reason);
        audit(admin, AdminActionType.SUSPEND_CAMPAIGN, AdminTargetType.CAMPAIGN,
                campaign.getId(), reason, ipAddress);
    }

    private void audit(User admin, AdminActionType type, AdminTargetType targetType,
                       Long targetId, String reason, String ipAddress) {
        AdminAction action = new AdminAction();
        action.setAdmin(admin);
        action.setActionType(type);
        action.setTargetType(targetType);
        action.setTargetId(targetId);
        action.setReason(reason);
        action.setIpAddress(ipAddress);
        adminActionRepository.save(action);
    }

    private String limit(String text) {
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private CampaignModerationResponse toResponse(Campaign c) {
        return new CampaignModerationResponse(c.getId(), c.getTitle(), c.getStatus(),
                c.getSuspensionReason(), c.getSuspendedAt());
    }
}