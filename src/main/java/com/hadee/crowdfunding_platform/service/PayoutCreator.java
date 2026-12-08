package com.hadee.crowdfunding_platform.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.PayoutTotals;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.entity.enums.VerificationStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PayoutCreator {

    private final CampaignRepository campaignRepository;
    private final PayoutRepository payoutRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final GiveLivesProperties props;

    // Creates the payout of ONE successful campaign. Returns the saved payout,
    // or null when no payout should be created (the reason is logged when it matters).
    @Transactional
    public Payout createFor(Long campaignId) {
        Campaign campaign = campaignRepository.findByIdWithCreator(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() != CampaignStatus.SUCCESSFUL) {
            return null;
        }

        // One payout per campaign
        if (payoutRepository.existsByCampaignId(campaignId)) {
            return null;
        }

        // Only a verified, not banned creator can be paid
        User creator = campaign.getCreator();
        if (creator.isBanned() || creator.getVerificationStatus() != VerificationStatus.VERIFIED) {
            log.warn("No payout for campaign {}: creator {} is banned or not verified",
                    campaignId, creator.getId());
            return null;
        }

        PayoutTotals totals = paymentTransactionRepository.sumForPayout(campaignId, PaymentStatus.SUCCESS);
        if (totals == null || totals.gross() == null || totals.gross().signum() <= 0) {
            log.error("No payout for campaign {}: it has no counted payments", campaignId);
            return null;
        }

        BigDecimal gross = totals.gross();
        BigDecimal fee = totals.fee();
        BigDecimal net = totals.net();
        if (fee.add(net).compareTo(gross) != 0) {
            log.error("No payout for campaign {}: fee {} + net {} is not gross {}",
                    campaignId, fee, net, gross);
            return null;
        }

        // Review rule (your decision A): looks at the TOTAL RAISED, not at what the creator receives
        boolean aboveThreshold = gross.compareTo(props.getPayoutReviewThreshold()) > 0;
        // Money that does not add up always needs a human look
        boolean mismatch = gross.compareTo(campaign.getCurrentAmount()) != 0;
        boolean needsReview = aboveThreshold || mismatch;

        Payout payout = new Payout();
        payout.setCampaign(campaign);
        payout.setCreator(creator);
        payout.setGrossAmount(gross);
        payout.setPlatformFee(fee);
        payout.setPayoutAmount(net);
        payout.setRequiresReview(needsReview);
        payout.setStatus(needsReview ? PayoutStatus.UNDER_REVIEW : PayoutStatus.PENDING);
        if (mismatch) {
            payout.setRemarks("Amount mismatch: campaign total " + campaign.getCurrentAmount()
                    + " but payments total " + gross + ". Check before release.");
        }
        return payoutRepository.save(payout);
    }
}