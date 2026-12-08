package com.hadee.crowdfunding_platform.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CampaignCloser {

    private final CampaignRepository campaignRepository;

    // Closes ONE campaign in its own transaction. Returns the new status,
    // or null when nothing was changed (not found, not open, or deadline not reached yet).
    // The campaign is loaded inside the transaction, so JPA saves the new status
    // automatically when the method ends. If a payment changed the same campaign at the same
    // moment, @Version makes this save fail, and the next job run simply tries again.
    @Transactional
    public CampaignStatus closeOne(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign == null) {
            return null;
        }

        // Only open campaigns are closed. SUSPENDED, DRAFT and closed ones are left alone.
        CampaignStatus current = campaign.getStatus();
        if (current != CampaignStatus.ACTIVE && current != CampaignStatus.GOAL_REACHED) {
            return null;
        }

        // Check the deadline again inside the transaction (it may have been extended)
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (campaign.getDeadline().isAfter(now)) {
            return null;
        }

        // One rule: goal met means SUCCESSFUL, otherwise FAILED
        boolean goalMet = campaign.getCurrentAmount().compareTo(campaign.getGoalAmount()) >= 0;
        CampaignStatus result = goalMet ? CampaignStatus.SUCCESSFUL : CampaignStatus.FAILED;
        campaign.setStatus(result);
        return result;
    }
}