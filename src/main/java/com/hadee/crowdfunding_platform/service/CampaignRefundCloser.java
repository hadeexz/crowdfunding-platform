package com.hadee.crowdfunding_platform.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CampaignRefundCloser {

    // A payment in one of these statuses still needs a refund (or is still counted)
    public static final List<PaymentStatus> OPEN_PAYMENT_STATUSES =
            List.of(PaymentStatus.SUCCESS, PaymentStatus.REFUND_INITIATED);

    private final CampaignRepository campaignRepository;
    private final DonationRepository donationRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;

    // FAILED -> REFUNDED, but only if at least one donation was refunded and no refund is
    // still open. Returns true if the campaign was changed.
    @Transactional
    public boolean markRefundedIfDone(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId).orElse(null);
        if (campaign == null || campaign.getStatus() != CampaignStatus.FAILED) {
            return false;
        }

        boolean anythingRefunded = donationRepository.existsByCampaignIdAndStatusIn(
                campaignId, List.of(DonationStatus.REFUNDED));
        if (!anythingRefunded) {
            return false; // a failed campaign with nothing to give back stays FAILED
        }

        boolean refundStillOpen = paymentTransactionRepository
                .existsByDonationCampaignIdAndStatusIn(campaignId, OPEN_PAYMENT_STATUSES);
        if (refundStillOpen) {
            return false;
        }

        campaign.setStatus(CampaignStatus.REFUNDED);
        return true;
    }
}