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
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.repository.AdminActionRepository;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

@ExtendWith(MockitoExtension.class)
class SuspendedRefundCloserTest {

    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private DonationRepository donationRepo;
    @Mock
    private PaymentTransactionRepository paymentRepo;
    @Mock
    private AdminActionRepository auditRepo;

    @InjectMocks
    private SuspendedRefundCloser closer;

    private Campaign campaign(CampaignStatus status) {
        Campaign c = new Campaign();
        c.setStatus(status);
        when(campaignRepo.findById(5L)).thenReturn(Optional.of(c));
        return c;
    }

    private void approved(boolean value) {
        when(auditRepo.existsByTargetTypeAndTargetIdAndActionType(
                AdminTargetType.CAMPAIGN, 5L, AdminActionType.APPROVE_CAMPAIGN_REFUND)).thenReturn(value);
    }

    @Test
    void approved_campaign_with_everything_refunded_becomes_refunded() {
        Campaign c = campaign(CampaignStatus.SUSPENDED);
        approved(true);
        when(donationRepo.existsByCampaignIdAndStatusIn(5L, List.of(DonationStatus.REFUNDED))).thenReturn(true);
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(5L, CampaignRefundCloser.OPEN_PAYMENT_STATUSES))
                .thenReturn(false);

        assertTrue(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.REFUNDED, c.getStatus());
    }

    @Test
    void a_refund_still_open_keeps_the_campaign_suspended() {
        Campaign c = campaign(CampaignStatus.SUSPENDED);
        approved(true);
        when(donationRepo.existsByCampaignIdAndStatusIn(5L, List.of(DonationStatus.REFUNDED))).thenReturn(true);
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(5L, CampaignRefundCloser.OPEN_PAYMENT_STATUSES))
                .thenReturn(true);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.SUSPENDED, c.getStatus());
    }

    @Test
    void a_campaign_without_an_admin_approval_is_never_marked_refunded() {
        Campaign c = campaign(CampaignStatus.SUSPENDED);
        approved(false);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.SUSPENDED, c.getStatus());
        verifyNoInteractions(donationRepo, paymentRepo);
    }

    @Test
    void a_campaign_that_is_not_suspended_is_left_alone() {
        Campaign c = campaign(CampaignStatus.FAILED);

        assertFalse(closer.markRefundedIfDone(5L));
        assertEquals(CampaignStatus.FAILED, c.getStatus());
        verifyNoInteractions(auditRepo, donationRepo, paymentRepo);
    }
}