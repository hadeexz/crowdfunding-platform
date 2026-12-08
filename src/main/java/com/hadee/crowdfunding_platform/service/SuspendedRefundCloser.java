package com.hadee.crowdfunding_platform.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.repository.AdminActionRepository;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SuspendedRefundCloser {

    private final CampaignRepository campaignRepository;
    private final DonationRepository donationRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final AdminActionRepository adminActionRepository;

    // Returns true if the campaign was moved to REFUNDED
    @Transactional
    public boolean markRefundedIfDone(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() != CampaignStatus.SUSPENDED) {
            return false;
        }
        // Only campaigns whose refund an admin approved
        if (!adminActionRepository.existsByTargetTypeAndTargetIdAndActionType(
                AdminTargetType.CAMPAIGN, campaignId, AdminActionType.APPROVE_CAMPAIGN_REFUND)) {
            return false;
        }
        // Something must really have been refunded
        if (!donationRepository.existsByCampaignIdAndStatusIn(campaignId, List.of(DonationStatus.REFUNDED))) {
            return false;
        }
        // ...and nothing may still be waiting to be refunded
        if (paymentTransactionRepository.existsByDonationCampaignIdAndStatusIn(
                campaignId, CampaignRefundCloser.OPEN_PAYMENT_STATUSES)) {
            return false;
        }
        campaign.setStatus(CampaignStatus.REFUNDED);
        return true;
    }
}