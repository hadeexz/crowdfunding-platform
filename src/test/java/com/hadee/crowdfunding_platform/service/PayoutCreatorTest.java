package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.PayoutTotals;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.VerificationStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;

@ExtendWith(MockitoExtension.class)
class PayoutCreatorTest {

    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private PayoutRepository payoutRepo;
    @Mock
    private PaymentTransactionRepository paymentRepo;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private PayoutCreator creator;

    private Campaign campaign(CampaignStatus status, String current, boolean banned,
                              VerificationStatus verification) {
        User user = new User();
        user.setId(7L);
        user.setBanned(banned);
        user.setVerificationStatus(verification);

        Campaign c = new Campaign();
        c.setId(5L);
        c.setCreator(user);
        c.setStatus(status);
        c.setCurrentAmount(new BigDecimal(current));
        when(campaignRepo.findByIdWithCreator(5L)).thenReturn(Optional.of(c));
        return c;
    }

    // Everything a normal payout needs, then runs the creator
    private Payout create(String gross, String fee, String net, String campaignCurrent) {
        campaign(CampaignStatus.SUCCESSFUL, campaignCurrent, false, VerificationStatus.VERIFIED);
        when(payoutRepo.existsByCampaignId(5L)).thenReturn(false);
        when(paymentRepo.sumForPayout(5L, PaymentStatus.SUCCESS)).thenReturn(
                new PayoutTotals(new BigDecimal(gross), new BigDecimal(fee), new BigDecimal(net)));
        when(props.getPayoutReviewThreshold()).thenReturn(new BigDecimal("50000"));
        when(payoutRepo.save(any(Payout.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return creator.createFor(5L);
    }

    @Test
    void small_campaign_payout_is_pending_without_review() {
        Payout p = create("1000.00", "100.00", "900.00", "1000.00");

        assertNotNull(p);
        assertEquals(PayoutStatus.PENDING, p.getStatus());
        assertFalse(p.isRequiresReview());
        assertEquals(0, new BigDecimal("1000").compareTo(p.getGrossAmount()));
        assertEquals(0, new BigDecimal("100").compareTo(p.getPlatformFee()));
        assertEquals(0, new BigDecimal("900").compareTo(p.getPayoutAmount()));
    }

    @Test
    void total_above_the_threshold_goes_under_review() {
        Payout p = create("60000.00", "6000.00", "54000.00", "60000.00");

        assertEquals(PayoutStatus.UNDER_REVIEW, p.getStatus());
        assertTrue(p.isRequiresReview());
    }

    @Test
    void exactly_the_threshold_does_not_need_review() {
        Payout p = create("50000.00", "5000.00", "45000.00", "50000.00");

        assertEquals(PayoutStatus.PENDING, p.getStatus());
        assertFalse(p.isRequiresReview());
    }

    @Test
    void review_is_decided_on_the_total_raised_not_on_what_the_creator_receives() {
        // raised 54,000 -> creator would get 48,600 (below 50,000), but review is still needed
        Payout p = create("54000.00", "5400.00", "48600.00", "54000.00");

        assertEquals(PayoutStatus.UNDER_REVIEW, p.getStatus());
        assertTrue(p.isRequiresReview());
    }

    @Test
    void a_mismatch_between_campaign_and_payments_goes_under_review_with_a_note() {
        Payout p = create("1000.00", "100.00", "900.00", "900.00");

        assertEquals(PayoutStatus.UNDER_REVIEW, p.getStatus());
        assertTrue(p.isRequiresReview());
        assertNotNull(p.getRemarks());
    }

    @Test
    void campaign_that_already_has_a_payout_is_skipped() {
        campaign(CampaignStatus.SUCCESSFUL, "1000.00", false, VerificationStatus.VERIFIED);
        when(payoutRepo.existsByCampaignId(5L)).thenReturn(true);

        assertNull(creator.createFor(5L));
        verify(payoutRepo, never()).save(any(Payout.class));
    }

    @Test
    void campaign_that_is_not_successful_is_skipped() {
        campaign(CampaignStatus.FAILED, "300.00", false, VerificationStatus.VERIFIED);

        assertNull(creator.createFor(5L));
        verifyNoInteractions(payoutRepo, paymentRepo);
    }

    @Test
    void banned_creator_gets_no_payout() {
        campaign(CampaignStatus.SUCCESSFUL, "1000.00", true, VerificationStatus.VERIFIED);
        when(payoutRepo.existsByCampaignId(5L)).thenReturn(false);

        assertNull(creator.createFor(5L));
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void creator_who_is_not_verified_gets_no_payout() {
        campaign(CampaignStatus.SUCCESSFUL, "1000.00", false, VerificationStatus.REJECTED);
        when(payoutRepo.existsByCampaignId(5L)).thenReturn(false);

        assertNull(creator.createFor(5L));
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void campaign_without_counted_payments_gets_no_payout() {
        campaign(CampaignStatus.SUCCESSFUL, "1000.00", false, VerificationStatus.VERIFIED);
        when(payoutRepo.existsByCampaignId(5L)).thenReturn(false);
        when(paymentRepo.sumForPayout(5L, PaymentStatus.SUCCESS)).thenReturn(new PayoutTotals(null, null, null));

        assertNull(creator.createFor(5L));
        verify(payoutRepo, never()).save(any(Payout.class));
    }
}