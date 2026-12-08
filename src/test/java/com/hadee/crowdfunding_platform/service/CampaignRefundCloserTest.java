package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

@ExtendWith(MockitoExtension.class)
class CampaignRefundCloserTest {

    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private DonationRepository donationRepo;
    @Mock
    private PaymentTransactionRepository paymentRepo;

    @InjectMocks
    private CampaignRefundCloser closer;

    private Campaign campaign(CampaignStatus status) {
        Campaign c = new Campaign();
        c.setStatus(status);
        when(campaignRepo.findById(5L)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void failed_campaign_with_everything_refunded_becomes_refunded() {
        Campaign c = campaign(CampaignStatus.FAILED);
        when(donationRepo.existsByCampaignIdAndStatusIn(5L, List.of(DonationStatus.REFUNDED))).thenReturn(true);
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(5L, CampaignRefundCloser.OPEN_PAYMENT_STATUSES))
                .thenReturn(false);

        assertTrue(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.REFUNDED, c.getStatus());
    }

    @Test
    void campaign_with_a_refund_still_open_stays_failed() {
        Campaign c = campaign(CampaignStatus.FAILED);
        when(donationRepo.existsByCampaignIdAndStatusIn(5L, List.of(DonationStatus.REFUNDED))).thenReturn(true);
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(5L, CampaignRefundCloser.OPEN_PAYMENT_STATUSES))
                .thenReturn(true);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.FAILED, c.getStatus());
    }

    @Test
    void failed_campaign_that_never_refunded_anything_stays_failed() {
        Campaign c = campaign(CampaignStatus.FAILED);
        when(donationRepo.existsByCampaignIdAndStatusIn(5L, List.of(DonationStatus.REFUNDED))).thenReturn(false);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.FAILED, c.getStatus());
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void campaign_that_is_not_failed_is_left_alone() {
        Campaign c = campaign(CampaignStatus.ACTIVE);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.ACTIVE, c.getStatus());
        verifyNoInteractions(donationRepo, paymentRepo);
    }
}